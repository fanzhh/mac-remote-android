package com.fanzhh.screenport.net

import android.util.Base64
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.ProfileStore
import com.fanzhh.screenport.data.SshAuth
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.LocalPortForwarder
import net.schmizz.sshj.connection.channel.direct.Parameters
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.PublicKey
import java.util.concurrent.TimeUnit

/** Transport abstraction: a direct TCP socket or one forwarded through SSH. */
interface RfbTransport : Closeable {
    fun open(): Socket
}

class DirectTransport(
    private val host: String,
    private val port: Int,
) : RfbTransport {
    private var socket: Socket? = null

    override fun open(): Socket {
        val s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        socket = s
        return s
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 10_000
    }
}

/**
 * Opens an SSH connection and a loopback port forward to the Mac's screen
 * sharing port, mirroring macOS screen-sharing encryption. Host keys use trust on
 * first use and are pinned afterwards.
 */
class SshTransport(
    private val profile: HostProfile,
    private val store: ProfileStore,
    private val cacheDir: File,
) : RfbTransport {
    @Volatile private var ssh: SSHClient? = null
    private val displaySessionLock = Any()
    private var displaySession: MacDisplaySession? = null
    private var forwarder: LocalPortForwarder? = null
    private var serverSocket: ServerSocket? = null
    private var targetSocket: Socket? = null

    override fun open(): Socket {
        val host = profile.effectiveSshHost.ifBlank {
            throw IOException("请填写 SSH 主机")
        }
        val user = profile.sshUser.ifBlank {
            throw IOException("请填写 SSH 用户名")
        }
        val port = profile.sshPort
        val client = createSshClient()
        client.connectTimeout = CONNECT_TIMEOUT_MS
        client.addHostKeyVerifier(tofuVerifier(host, port))
        client.connect(host, port)
        ssh = client

        when (profile.sshAuth) {
            SshAuth.PASSWORD -> {
                if (profile.sshPassword.isEmpty()) throw IOException("请填写 SSH 密码")
                client.authPassword(user, profile.sshPassword)
            }
            SshAuth.PRIVATE_KEY -> {
                if (profile.sshKey.isBlank()) throw IOException("请粘贴或导入 SSH 私钥")
                val keyFile = File.createTempFile("screenport_key_", ".pem", cacheDir)
                try {
                    keyFile.writeText(profile.sshKey)
                    val provider = if (profile.sshPassword.isBlank()) {
                        client.loadKeys(keyFile.absolutePath)
                    } else {
                        client.loadKeys(keyFile.absolutePath, profile.sshPassword)
                    }
                    client.authPublickey(user, provider)
                } finally {
                    runCatching { keyFile.delete() }
                }
            }
        }

        val loopback = InetAddress.getLoopbackAddress()
        val localServer = ServerSocket(0, 50, loopback)
        serverSocket = localServer
        val parameters = screenSharingForwardParameters(loopback, localServer.localPort, profile.port)
        val localForwarder = client.newLocalPortForwarder(parameters, localServer)
        forwarder = localForwarder
        Thread({
            runCatching { localForwarder.listen() }
        }, "screenport-ssh-forward").apply {
            isDaemon = true
            start()
        }

        val socket = Socket()
        socket.tcpNoDelay = true
        socket.connect(
            InetSocketAddress(loopback, localServer.localPort),
            CONNECT_TIMEOUT_MS,
        )
        targetSocket = socket
        return socket
    }

    internal fun adaptMacDisplay(width: Int, height: Int) {
        val client = ssh ?: throw IOException("SSH 已断开")
        val displayplacer = "PATH=/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin LC_ALL=C displayplacer"

        fun runCommand(arguments: String): String = client.startSession().use { session ->
            val command = session.exec("$displayplacer $arguments")
            command.join(10, TimeUnit.SECONDS)
            command.close()
            when (command.exitStatus) {
                0 -> command.inputStream.bufferedReader().readText()
                127 -> throw IOException("请先在 Mac 上运行 brew install displayplacer")
                null -> throw IOException("等待 Mac 调整分辨率超时")
                else -> throw IOException("Mac 无法调整分辨率，请确认当前用户已登录桌面")
            }
        }

        val adjustment = selectMacDisplayMode(runCommand("list"), width, height) ?: return
        val existing = synchronized(displaySessionLock) { displaySession }
        val active = existing ?: openDisplaySession(client, adjustment)
        active.apply(adjustment)
        if (selectMacDisplayMode(runCommand("list"), width, height) != null) {
            throw IOException("Mac 未应用目标分辨率，请检查显示器支持的模式")
        }
    }

    private fun openDisplaySession(
        client: SSHClient,
        adjustment: MacDisplayAdjustment,
    ): MacDisplaySession {
        val channel = client.startSession()
        try {
            val command = channel.exec(adjustment.sessionCommand())
            return synchronized(displaySessionLock) {
                if (ssh !== client) throw IOException("SSH 已断开")
                MacDisplaySession(command, adjustment).also { displaySession = it }
            }
        } catch (failure: Exception) {
            runCatching { channel.close() }
            throw failure
        }
    }

    private class MacDisplaySession(
        private val command: Session.Command,
        private val original: MacDisplayAdjustment,
    ) {
        private val replies = command.inputStream.bufferedReader()

        fun apply(adjustment: MacDisplayAdjustment) {
            if (adjustment.displayId != original.displayId || adjustment.rotation != original.rotation) {
                throw IOException("Mac 的显示器配置已变化，请重新连接后再调整")
            }
            command.outputStream.write("${adjustment.targetMode}\n".toByteArray(Charsets.US_ASCII))
            command.outputStream.flush()
            if (replies.readLine() != "ok") {
                throw IOException("Mac 无法调整分辨率，请确认当前用户已登录桌面")
            }
        }

        fun finish() {
            command.outputStream.close()
            command.join(5, TimeUnit.SECONDS)
        }
    }

    private fun tofuVerifier(host: String, port: Int): HostKeyVerifier {
        return object : HostKeyVerifier {
            override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
                val fingerprint = sha256(key.encoded)
                val stored = store.sshHostKeyFingerprint(host, port)
                if (stored == null) {
                    store.saveSshHostKeyFingerprint(host, port, fingerprint)
                    return true
                }
                return stored == fingerprint
            }

            override fun findExistingAlgorithms(hostname: String, port: Int): List<String> = emptyList()
        }
    }

    private fun sha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return Base64.encodeToString(digest, Base64.NO_WRAP or Base64.NO_PADDING)
    }

    override fun close() {
        val (client, activeDisplay) = synchronized(displaySessionLock) {
            (ssh to displaySession).also {
                ssh = null
                displaySession = null
            }
        }
        runCatching { targetSocket?.close() }
        runCatching { forwarder?.close() }
        runCatching { serverSocket?.close() }
        targetSocket = null
        forwarder = null
        serverSocket = null
        if (activeDisplay == null) {
            runCatching { client?.disconnect() }
        } else {
            Thread({
                runCatching { activeDisplay.finish() }
                runCatching { client?.disconnect() }
            }, "screenport-display-restore").start()
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
    }
}

internal fun screenSharingForwardParameters(
    phoneLoopback: InetAddress,
    phonePort: Int,
    macScreenSharingPort: Int,
): Parameters = Parameters(phoneLoopback.hostAddress, phonePort, "127.0.0.1", macScreenSharingPort)

fun createTransport(profile: HostProfile, store: ProfileStore, cacheDir: File): RfbTransport {
    return if (profile.sshEnabled) {
        SshTransport(profile, store, cacheDir)
    } else {
        DirectTransport(profile.host, profile.port)
    }
}
