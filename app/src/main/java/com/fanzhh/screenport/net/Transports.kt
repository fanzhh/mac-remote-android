package com.fanzhh.screenport.net

import android.util.Base64
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.ProfileStore
import com.fanzhh.screenport.data.SshAuth
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.LocalPortForwarder
import net.schmizz.sshj.connection.channel.direct.Parameters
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
        val client = SSHClient()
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

        val localServer = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        serverSocket = localServer
        val parameters = Parameters(
            "127.0.0.1",
            profile.port,
            "127.0.0.1",
            localServer.localPort,
        )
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
            InetSocketAddress(InetAddress.getLoopbackAddress(), localServer.localPort),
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
        runCommand(adjustment)
        if (selectMacDisplayMode(runCommand("list"), width, height) != null) {
            throw IOException("Mac 未应用目标分辨率，请检查显示器支持的模式")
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
        runCatching { targetSocket?.close() }
        runCatching { forwarder?.close() }
        runCatching { serverSocket?.close() }
        runCatching { ssh?.disconnect() }
        targetSocket = null
        forwarder = null
        serverSocket = null
        ssh = null
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
    }
}

fun createTransport(profile: HostProfile, store: ProfileStore, cacheDir: File): RfbTransport {
    return if (profile.sshEnabled) {
        SshTransport(profile, store, cacheDir)
    } else {
        DirectTransport(profile.host, profile.port)
    }
}
