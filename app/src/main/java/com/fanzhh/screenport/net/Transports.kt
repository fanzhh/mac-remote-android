package com.fanzhh.screenport.net

import android.util.Base64
import android.util.Log
import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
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
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.PublicKey
import java.util.Base64 as JavaBase64

/** Transport abstraction: a direct TCP socket or one forwarded through SSH. */
interface RfbTransport : Closeable {
    fun open(): Socket

    /** Opens an additional RFB socket over the same transport for seamless renegotiation. */
    fun openAdditionalSocket(): Socket = open()
}

class SshConnectionException(message: String, cause: Throwable? = null) : IOException(message, cause)

class DirectTransport(
    private val host: String,
    private val port: Int,
) : RfbTransport {
    private val lock = Any()
    private var activeSocket: Socket? = null
    @Volatile private var closed = false

    override fun open(): Socket {
        if (closed) throw IOException("连接已关闭")
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
        val previous = synchronized(lock) {
            if (closed) {
                runCatching { socket.close() }
                throw IOException("连接已关闭")
            }
            val old = activeSocket
            activeSocket = socket
            old
        }
        runCatching { previous?.close() }
        return socket
    }

    override fun close() {
        closed = true
        val socket = synchronized(lock) {
            activeSocket.also { activeSocket = null }
        }
        runCatching { socket?.close() }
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
    private val transportLock = Any()
    private val clipboardLock = Any()
    private var closed = false
    private var forwarder: LocalPortForwarder? = null
    private var serverSocket: ServerSocket? = null
    private var targetSocket: Socket? = null
    @Volatile private var clipboardChannel: ClipboardChannel? = null
    @Volatile private var pendingClipboardClient: SSHClient? = null

    private class ClipboardChannel(
        val client: SSHClient,
        val session: Session,
        val command: Session.Command,
        val writer: OutputStream,
        val reader: BufferedReader,
    ) : Closeable {
        override fun close() {
            runCatching { writer.close() }
            runCatching { command.close() }
            runCatching { session.close() }
            runCatching { client.socket?.close() }
            runCatching { client.disconnect() }
        }
    }

    override fun open(): Socket {
        val client = connectAndAuthenticate()
        synchronized(transportLock) {
            ensureOpen()
            ssh = client
        }
        client.socket.soTimeout = 0

        val loopback = InetAddress.getByName("127.0.0.1")
        synchronized(transportLock) {
            ensureOpen()
            // Cap the forwarding channel window to 256 KB (instead of sshj's 2 MB
            // default) so a slow WAN / Tailscale DERP link cannot queue 10+ seconds
            // of stale VNC frames ahead of user clicks and keystrokes.
            client.connection.windowSize = SSH_FORWARD_WINDOW_BYTES
            client.connection.keepAlive.apply {
                keepAliveInterval = 20
                start()
            }
            val localServer = noDelayLoopbackServerSocket(loopback)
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
                    runCatching { targetSocket?.close() }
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

    override fun openAdditionalSocket(): Socket = openForwardedSocket()

    /**
     * Opens a new RFB socket through the already-authenticated SSH tunnel and
     * active local port forwarder, avoiding a full SSH reconnect when
     * renegotiating virtual-display pixel format.
     */
    internal fun openForwardedSocket(): Socket {
        val localPort = synchronized(transportLock) {
            ensureOpen()
            serverSocket?.localPort ?: throw IOException("SSH 隧道未就绪")
        }
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), localPort), CONNECT_TIMEOUT_MS)
        synchronized(transportLock) {
            if (closed) {
                runCatching { socket.close() }
                throw IOException("SSH 已断开")
            }
            targetSocket = socket
        }
        return socket
    }

    private fun connectAndAuthenticate(onCreated: ((SSHClient) -> Unit)? = null): SSHClient {
        val host = profile.effectiveSshHost.ifBlank {
            throw SshConnectionException(I18n.t(R.string.err_ssh_missing_host, "Please enter the SSH host."))
        }
        val user = profile.sshUser.ifBlank {
            throw SshConnectionException(I18n.t(R.string.err_ssh_missing_user, "Please enter the SSH username."))
        }
        val port = profile.sshPort
        val client = createSshClient()
        onCreated?.invoke(client)
        client.connectTimeout = CONNECT_TIMEOUT_MS
        client.timeout = CONNECT_TIMEOUT_MS
        client.transport.timeoutMs = CONNECT_TIMEOUT_MS
        client.addHostKeyVerifier(tofuVerifier(host, port))
        try {
            client.connect(host, port)
            // Disable Nagle on the outer SSH TCP socket so small mouse clicks,
            // keystrokes, and SSH window-adjust packets leave immediately.
            runCatching { client.socket?.tcpNoDelay = true }
        } catch (failure: Exception) {
            Log.w("ScreenPort", "SSH connection setup failed", failure)
            runCatching { client.socket?.close() }
            runCatching { client.disconnect() }
            val message = when (failure) {
                is UnknownHostException -> I18n.t(R.string.err_ssh_unknown_host, "Cannot find SSH host %1\$s. Check the address.", profile.sshEndpoint)
                is SocketTimeoutException -> I18n.t(R.string.err_ssh_timeout, "SSH connection timed out. Ensure %1\$s is reachable and macOS Remote Login is enabled.", profile.sshEndpoint)
                is TransportException -> when (failure.disconnectReason) {
                    DisconnectReason.HOST_KEY_NOT_VERIFIABLE ->
                        I18n.t(R.string.err_ssh_hostkey, "SSH host key verification failed.")
                    else -> I18n.t(R.string.err_ssh_connect_failed, "Cannot connect to SSH %1\$s.", profile.sshEndpoint)
                }
                else -> I18n.t(R.string.err_ssh_connect_failed, "Cannot connect to SSH %1\$s.", profile.sshEndpoint)
            }
            throw SshConnectionException(message, failure)
        }
        try {
            authenticate(client, user)
        } catch (failure: UserAuthException) {
            closeClientQuietly(client)
            throw SshConnectionException(I18n.t(R.string.err_ssh_auth_rejected, "SSH authentication failed."), failure)
        } catch (failure: TransportException) {
            closeClientQuietly(client)
            throw SshConnectionException("SSH 在认证阶段断开。请确认 Mac 在线且远程登录可用。", failure)
        } catch (failure: SshConnectionException) {
            closeClientQuietly(client)
            throw failure
        } catch (failure: IOException) {
            closeClientQuietly(client)
            throw SshConnectionException("SSH 无法读取认证凭据，请检查私钥格式或重新导入私钥。", failure)
        }
        return client
    }

    private fun closeClientQuietly(client: SSHClient) {
        runCatching { client.socket?.close() }
        runCatching { client.disconnect() }
    }

    private fun noDelayLoopbackServerSocket(loopback: InetAddress): ServerSocket {
        return object : ServerSocket(0, 4, loopback) {
            override fun accept(): Socket {
                val accepted = super.accept()
                runCatching { accepted.tcpNoDelay = true }
                return accepted
            }
        }
    }

    private fun ensureOpen() {
        if (closed) throw IOException("SSH 已断开")
    }

    private fun authenticate(client: SSHClient, user: String) {
        when (profile.sshAuth) {
            SshAuth.PASSWORD -> {
                if (profile.sshPassword.isEmpty()) throw SshConnectionException(I18n.t(R.string.err_ssh_missing_password, "Please enter the SSH password."))
                client.authPassword(user, profile.sshPassword)
            }
            SshAuth.PRIVATE_KEY -> {
                if (profile.sshKey.isBlank()) throw SshConnectionException(I18n.t(R.string.err_ssh_missing_key, "Please paste or import an SSH private key."))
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

    /**
     * Writes UTF-8 text to the Mac pasteboard over a dedicated out-of-band SSH
     * connection with a persistent helper loop. Separating this from the VNC
     * forwarding TCP stream prevents megabytes of incoming screen frames from
     * head-of-line blocking clipboard writes, and cuts each paste from 4 SSH
     * channel round-trips down to 1.
     */
    internal fun copyTextToMac(text: String) {
        val reply = executeClipboardCommand(encodeClipboardLine(text), "write", text.length)
        if (reply != "OK") throw IOException("Mac 剪贴板写入失败")
    }

    /**
     * Reads the Mac's current plain-text clipboard via the persistent out-of-band
     * SSH helper (`pbpaste | base64`). Returns empty string when the Mac clipboard
     * has no text (e.g. empty or image-only).
     */
    internal fun readTextFromMac(): String {
        val reply = executeClipboardCommand("GET\n", "read", 0)
        return decodeClipboardReply(reply) ?: throw IOException("无法解析 Mac 剪贴板返回")
    }

    private fun executeClipboardCommand(commandLine: String, op: String, length: Int): String {
        synchronized(clipboardLock) {
            if (closed || ssh == null) throw IOException("SSH 已断开")
            val lineBytes = commandLine.toByteArray(Charsets.US_ASCII)
            val started = System.nanoTime()
            var response: String? = null
            var failure: Throwable? = null
            val worker = Thread({
                try {
                    response = sendClipboardWithRetry(lineBytes)
                } catch (error: Throwable) {
                    failure = error
                }
            }, "screenport-clipboard-$op").apply { isDaemon = true }
            worker.start()
            worker.join(CLIPBOARD_TIMEOUT_MS)
            val elapsed = (System.nanoTime() - started) / 1_000_000
            if (worker.isAlive) {
                val stale = clipboardChannel.also { clipboardChannel = null }
                val pending = pendingClipboardClient.also { pendingClipboardClient = null }
                if (stale != null) closeAsync(stale)
                if (pending != null) closeAsync(Closeable { closeClientQuietly(pending) })
                worker.interrupt()
                Log.w("ScreenPortTiming", "ssh clipboard $op timeout after ${elapsed}ms len=$length")
                throw IOException("SSH 剪贴板操作超时（8 秒），已停止等待")
            }
            val error = failure
            if (op == "write" || error != null) {
                Log.d(
                    "ScreenPortTiming",
                    "ssh clipboard $op ${if (error == null) "ok" else "failed"} in ${elapsed}ms len=$length" +
                        (error?.message?.let { ": $it" } ?: ""),
                )
            }
            when (error) {
                null -> return response ?: throw IOException("SSH 剪贴板通道已关闭")
                is IOException -> throw error
                else -> throw IOException("Mac 剪贴板操作失败", error)
            }
        }
    }

    private fun sendClipboardWithRetry(lineBytes: ByteArray): String {
        val existing = clipboardChannel
        if (existing != null) {
            try {
                return sendClipboardLine(existing, lineBytes)
            } catch (_: IOException) {
                if (clipboardChannel === existing) clipboardChannel = null
                closeAsync(existing)
            }
        }
        if (closed) throw IOException("SSH 已断开")
        val fresh = openClipboardChannel()
        clipboardChannel = fresh
        try {
            return sendClipboardLine(fresh, lineBytes)
        } catch (error: IOException) {
            if (clipboardChannel === fresh) clipboardChannel = null
            closeAsync(fresh)
            throw error
        }
    }

    private fun sendClipboardLine(channel: ClipboardChannel, lineBytes: ByteArray): String {
        channel.writer.write(lineBytes)
        channel.writer.flush()
        return channel.reader.readLine() ?: throw IOException("SSH 剪贴板通道已关闭")
    }

    private fun openClipboardChannel(): ClipboardChannel {
        val client = connectAndAuthenticate(onCreated = { pendingClipboardClient = it })
        try {
            if (closed) throw IOException("SSH 已断开")
            client.socket.soTimeout = 0
            client.connection.keepAlive.apply {
                keepAliveInterval = 20
                start()
            }
            val session = client.startSession()
            val command = session.exec(CLIPBOARD_HELPER_COMMAND)
            val reader = BufferedReader(InputStreamReader(command.inputStream, Charsets.US_ASCII))
            pendingClipboardClient = null
            return ClipboardChannel(client, session, command, command.outputStream, reader)
        } catch (error: Throwable) {
            pendingClipboardClient = null
            closeClientQuietly(client)
            throw error
        }
    }

    private fun closeAsync(resource: Closeable) {
        Thread({ runCatching { resource.close() } }, "screenport-ssh-close").apply {
            isDaemon = true
            start()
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
        val clip = clipboardChannel.also { clipboardChannel = null }
        val pending = pendingClipboardClient.also { pendingClipboardClient = null }
        val client = synchronized(transportLock) {
            if (closed) return
            closed = true
            runCatching { targetSocket?.close() }
            runCatching { serverSocket?.close() }
            runCatching { forwarder?.close() }
            targetSocket = null
            forwarder = null
            serverSocket = null
            ssh.also { ssh = null }
        }
        if (clip != null) closeAsync(clip)
        if (pending != null) closeAsync(Closeable { closeClientQuietly(pending) })
        if (client != null) {
            runCatching { client.socket?.close() }
            runCatching { client.disconnect() }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val CLIPBOARD_TIMEOUT_MS = 8_000L
        internal const val SSH_FORWARD_WINDOW_BYTES = 256L * 1024L
        internal const val CLIPBOARD_HELPER_COMMAND =
            "while IFS= read -r line; do case \"\$line\" in " +
                "GET) b64=\$(LC_ALL=en_US.UTF-8 /usr/bin/pbpaste 2>/dev/null | /usr/bin/head -c 262144 | /usr/bin/base64 | /usr/bin/tr -d '\\r\\n'); printf 'CLIP %s\\n' \"\$b64\";; " +
                "SET\\ *) printf '%s' \"\${line#SET }\" | /usr/bin/base64 -D | LC_ALL=en_US.UTF-8 /usr/bin/pbcopy && printf 'OK\\n' || printf 'ERR\\n';; " +
                "*) printf 'ERR\\n';; esac; done"
    }
}

internal fun encodeClipboardLine(text: String): String =
    "SET " + JavaBase64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8)) + "\n"

internal fun decodeClipboardReply(reply: String): String? {
    if (!reply.startsWith("CLIP ")) return null
    val b64 = reply.removePrefix("CLIP ").trim()
    if (b64.isEmpty()) return ""
    return runCatching {
        String(JavaBase64.getDecoder().decode(b64), Charsets.UTF_8)
    }.getOrNull()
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
