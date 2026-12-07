package com.fanzhh.screenport.net

import android.util.Base64
import android.util.Log
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.ProfileStore
import com.fanzhh.screenport.data.SshAuth
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.LocalPortForwarder
import net.schmizz.sshj.connection.channel.direct.Parameters
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.common.DisconnectReason
import net.schmizz.sshj.transport.TransportException
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.UserAuthException
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.PublicKey
import java.util.concurrent.TimeUnit

/** Transport abstraction: a direct TCP socket or one forwarded through SSH. */
interface RfbTransport : Closeable {
    fun open(): Socket
}

class SshConnectionException(message: String, cause: Throwable? = null) : IOException(message, cause)

class DirectTransport(
    private val host: String,
    private val port: Int,
) : RfbTransport {
    private val socket = Socket()

    override fun open(): Socket {
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        return socket
    }

    override fun close() {
        socket.close()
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
    private var closed = false
    private var displaySession: MacDisplaySession? = null
    private var forwarder: LocalPortForwarder? = null
    private var serverSocket: ServerSocket? = null
    private var targetSocket: Socket? = null

    override fun open(): Socket {
        val host = profile.effectiveSshHost.ifBlank {
            throw SshConnectionException("请填写 SSH 主机")
        }
        val user = profile.sshUser.ifBlank {
            throw SshConnectionException("请填写 SSH 用户名")
        }
        val port = profile.sshPort
        val client = createSshClient()
        client.connectTimeout = CONNECT_TIMEOUT_MS
        client.timeout = CONNECT_TIMEOUT_MS
        client.transport.timeoutMs = CONNECT_TIMEOUT_MS
        client.addHostKeyVerifier(tofuVerifier(host, port))
        synchronized(displaySessionLock) {
            ensureOpen()
            ssh = client
        }
        try {
            client.connect(host, port)
        } catch (failure: Exception) {
            Log.w("ScreenPort", "SSH connection setup failed", failure)
            runCatching { client.socket?.close() }
            runCatching { client.disconnect() }
            val message = when (failure) {
                is UnknownHostException -> "找不到 SSH 主机 ${profile.sshEndpoint}，请检查地址。"
                is SocketTimeoutException -> "SSH 连接超时，请确认 ${profile.sshEndpoint} 可达，且 Mac 已开启远程登录。"
                is TransportException -> when (failure.disconnectReason) {
                    DisconnectReason.HOST_KEY_NOT_VERIFIABLE ->
                        "SSH 主机密钥验证失败。请核对主机地址和密钥；确认 Mac 已更换密钥后，可删除这台电脑的配置再重新添加。"
                    else -> "SSH 协商失败，请检查 ${profile.sshEndpoint} 的远程登录服务。"
                }
                else -> "无法连接 SSH ${profile.sshEndpoint}，请检查网络、端口和 Mac 的远程登录。"
            }
            throw SshConnectionException(message, failure)
        }
        try {
            authenticate(client, user)
        } catch (failure: UserAuthException) {
            val credential = if (profile.sshAuth == SshAuth.PASSWORD) "密码" else "私钥及口令"
            throw SshConnectionException("SSH 认证被拒绝。请检查用户名、$credential 和 Mac 的远程登录用户权限。", failure)
        } catch (failure: TransportException) {
            throw SshConnectionException("SSH 在认证阶段断开。请确认 Mac 在线且远程登录可用。", failure)
        } catch (failure: SshConnectionException) {
            throw failure
        } catch (failure: IOException) {
            throw SshConnectionException("SSH 无法读取认证凭据，请检查私钥格式或重新导入私钥。", failure)
        }
        client.socket.soTimeout = 0

        val loopback = InetAddress.getByName("127.0.0.1")
        synchronized(displaySessionLock) {
            ensureOpen()
            client.connection.keepAlive.apply {
                keepAliveInterval = 20
                start()
            }
            val localServer = ServerSocket(0, 1, loopback)
            serverSocket = localServer
            val parameters = screenSharingForwardParameters(loopback, localServer.localPort, profile.port)
            val localForwarder = client.newLocalPortForwarder(parameters, localServer)
            forwarder = localForwarder
            val socket = Socket()
            targetSocket = socket
            Thread({
                try {
                    localForwarder.listen()
                } catch (_: IOException) {
                    runCatching { socket.close() }
                }
            }, "screenport-ssh-forward").apply {
                isDaemon = true
                start()
            }
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(loopback, localServer.localPort), CONNECT_TIMEOUT_MS)
            return socket
        }
    }

    private fun ensureOpen() {
        if (closed) throw IOException("SSH 已断开")
    }

    private fun authenticate(client: SSHClient, user: String) {
        when (profile.sshAuth) {
            SshAuth.PASSWORD -> {
                if (profile.sshPassword.isEmpty()) throw SshConnectionException("请填写 SSH 密码")
                client.authPassword(user, profile.sshPassword)
            }
            SshAuth.PRIVATE_KEY -> {
                if (profile.sshKey.isBlank()) throw SshConnectionException("请粘贴或导入 SSH 私钥")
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
    }

    internal fun copyTextToMac(text: String) {
        val client = ssh ?: throw IOException("SSH 已断开")
        client.startSession().use { session ->
            val command = session.exec("LC_ALL=en_US.UTF-8 /usr/bin/pbcopy")
            command.outputStream.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            command.join(8, TimeUnit.SECONDS)
            if (command.exitStatus != 0) throw IOException("Mac 剪贴板写入失败")
        }
    }

    private fun runDisplayPlacer(client: SSHClient, arguments: String): String {
        val displayplacer = "PATH=/opt/homebrew/bin:/usr/local/bin:/usr/bin:/bin LC_ALL=C displayplacer"
        return client.startSession().use { session ->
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
    }

    internal fun querySupportedMacDisplayModes(): List<SupportedDisplayMode> {
        val client = ssh ?: throw IOException("SSH 已断开")
        return listSupportedDisplayModes(runDisplayPlacer(client, "list"))
    }

    internal fun adaptMacDisplay(width: Int, height: Int): Pair<Int, Int> {
        val client = ssh ?: throw IOException("SSH 已断开")
        val initialListing = runDisplayPlacer(client, "list")
        val adjustment = selectMacDisplayMode(initialListing, width, height)
            ?: return currentMacDisplaySize(initialListing)
        val existing = synchronized(displaySessionLock) { displaySession }
        val active = existing ?: openDisplaySession(client, adjustment)
        active.apply(adjustment)
        val afterListing = runDisplayPlacer(client, "list")
        if (selectMacDisplayMode(afterListing, width, height) != null) {
            throw IOException("Mac 未应用目标分辨率，请检查显示器支持的模式")
        }
        return currentMacDisplaySize(afterListing)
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
            if (closed) return
            closed = true
            runCatching { targetSocket?.close() }
            runCatching { serverSocket?.close() }
            runCatching { forwarder?.close() }
            targetSocket = null
            forwarder = null
            serverSocket = null
            (ssh to displaySession).also {
                ssh = null
                displaySession = null
            }
        }
        if (client != null) {
            if (activeDisplay == null) runCatching { client.socket?.close() }
            else runCatching { activeDisplay.finish() }
            runCatching { client.disconnect() }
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
