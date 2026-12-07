package com.fanzhh.screenport.protocol

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.DataFormatException
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

/**
 * A small but complete RFB 3.8 client: none / VNC password / Apple ARD (type
 * 30) authentication, Raw, CopyRect and ZRLE encodings, DesktopSize resize and
 * clipboard text.
 *
 * Deliberately free of Android imports so the wire protocol is unit-testable.
 */
class RfbClient(
    rawInput: InputStream,
    rawOutput: OutputStream,
    private val credentials: Credentials,
    private val callbacks: RfbCallbacks,
    private val options: RfbOptions = RfbOptions(),
) : Closeable {

    private val input = DataInputStream(BufferedInputStream(rawInput, 128 * 1024))
    private val output = DataOutputStream(BufferedOutputStream(rawOutput, 64 * 1024))
    private val random = SecureRandom()
    private val writeLock = Any()
    private val pixelsLock = Any()
    private val displayLock = Any()
    private var virtualLayoutReceived = false
    private var displayResizeInProgress = false
    private var fullFramePending = false
    private var ardKeyboardCipher: Cipher? = null
    private var requestedDisplaySize: Pair<Int, Int>? = null
    private var lastRequestedDisplaySize: Pair<Int, Int>? = null

    @Volatile
    private var closed = false

    @Volatile
    var width: Int = 0
        private set

    @Volatile
    var height: Int = 0
        private set

    @Volatile
    var desktopName: String = ""
        private set

    @Volatile
    var framesReceived: Long = 0
        private set

    @Volatile
    var lastAuthMethod: String = ""
        private set

    var isAppleServer: Boolean = false
        private set

    /** Receives short, content-free diagnostics for the session log. */
    @Volatile
    internal var onDiagnostic: ((String) -> Unit)? = null

    private var pixels = IntArray(0)

    // Written and read on the RFB reader thread, including onFrame callbacks.
    internal var lastPixelFrameNanos = 0L
        private set
    internal var activeFrameReceiveNanos = 0L
        private set
    private var lastArmDiagnosticNanos = 0L

    private var inflater: Inflater? = null
    private var scratchBytes = ByteArray(0)
    private var scratchInts = IntArray(0)
    private var scratchInflated = ByteArray(64 * 1024)

    // ---------------------------------------------------------------------
    // Handshake
    // ---------------------------------------------------------------------

    fun connect() {
        val serverMinor = readServerVersion()
        isAppleServer = serverMinor == 889
        if (options.appleVirtualDisplay && serverMinor != 889) {
            throw RfbException("Mac 未提供 Apple RFB 003.889，无法使用实验虚拟显示器")
        }
        val minor = when {
            options.appleVirtualDisplay -> 889
            serverMinor >= 8 -> 8
            serverMinor == 7 -> 7
            else -> 3
        }
        sendProtocolVersion(minor)
        securityHandshake(minor)

        // ClientInit: shared desktop.
        output.writeByte(if (options.appleVirtualDisplay) 0x81 else if (options.shared) 1 else 0)
        output.flush()

        readServerInit()
        if (options.appleVirtualDisplay) {
            writeMessage {
                writeAppleDisplayConfiguration(
                    3840, 2160, dynamic = false,
                    minimumMaximumHeight = requestedDisplaySize?.second ?: 2160,
                )
            }
        }
        sendSetPixelFormat()
        sendSetEncodings()
        if (!options.viewOnly) setViewOnly(false)
        if (options.appleVirtualDisplay) {
            try {
                while (!closed && (!virtualLayoutReceived || displayResizeInProgress)) readServerMessage()
            } catch (failure: java.net.SocketTimeoutException) {
                val message = if (virtualLayoutReceived) {
                    val target = lastRequestedDisplaySize
                    "Mac 已创建虚拟显示器，但未确认尺寸 ${target?.first}×${target?.second}（当前 ${width}×${height}）"
                } else {
                    "Mac 未确认创建虚拟显示器"
                }
                throw RfbException(message, failure)
            }
        } else {
            sendUpdateRequest(incremental = false)
        }
        callbacks.onConnected(desktopName, width, height)
    }

    private fun readServerVersion(): Int {
        val bytes = ByteArray(12)
        input.readFully(bytes)
        val text = String(bytes, Charsets.US_ASCII)
        val match = Regex("RFB (\\d{3})\\.(\\d{3})").find(text)
            ?: throw RfbException("无法识别的服务器版本：${text.trim()}")
        val major = match.groupValues[1].toInt()
        val minor = match.groupValues[2].toInt()
        if (major != 3) throw RfbException("不支持的 RFB 版本：$text")
        return minor
    }

    private fun sendProtocolVersion(minor: Int) {
        val text = "RFB 003." + minor.toString().padStart(3, '0') + "\n"
        output.write(text.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun securityHandshake(minor: Int): String {
        val offered: List<Int>
        if (minor >= 7) {
            val count = input.readUnsignedByte()
            if (count == 0) {
                throw RfbException(readReason().ifBlank { "服务器拒绝连接" })
            }
            offered = List(count) { input.readUnsignedByte() }
        } else {
            val type = input.readInt()
            if (type == 0) throw RfbException(readReason().ifBlank { "服务器拒绝连接" })
            offered = listOf(type)
        }

        val chosen = if (options.appleVirtualDisplay) {
            if (30 !in offered || credentials.username.isBlank() || credentials.password.isBlank() ||
                credentials.authMode !in setOf(AuthMode.AUTO, AuthMode.MAC_ACCOUNT)
            ) {
                throw RfbException("Mac 虚拟显示器需要使用 Mac 登录账户认证")
            }
            30
        } else {
            chooseSecurity(offered)
        }
        if (minor >= 7) {
            output.writeByte(chosen)
            output.flush()
        }

        lastAuthMethod = when (chosen) {
            30 -> {
                authenticateApple()
                "Mac 登录账户"
            }
            2 -> {
                authenticateVnc()
                "VNC 密码"
            }
            1 -> "无认证"
            else -> throw RfbException("不支持的认证方式：$chosen")
        }

        val needsSecurityResult = minor >= 8 || chosen != 1
        if (needsSecurityResult) {
            val result = input.readInt()
            if (result != 0) {
                val reason = if (minor == 8) readReason() else ""
                throw RfbException(reason.ifBlank { "认证失败（错误码 $result）" })
            }
        }
        callbacks.onAuthenticated(lastAuthMethod)
        return lastAuthMethod
    }

    private fun chooseSecurity(offered: List<Int>): Int {
        val types = offered.toSet()
        fun requireType(type: Int, message: String): Int {
            if (type !in types) throw RfbException(message)
            return type
        }

        return when (credentials.authMode) {
            AuthMode.MAC_ACCOUNT -> {
                if (credentials.username.isBlank() || credentials.password.isBlank()) {
                    throw RfbException("Apple 认证需要 Mac 用户名和登录密码")
                }
                requireType(30, "这台 Mac 不允许使用登录账户认证，请在共享设置中启用屏幕共享")
            }
            AuthMode.VNC_PASSWORD -> {
                if (credentials.password.isBlank()) throw RfbException("请填写 VNC 密码")
                requireType(2, "服务器未启用 VNC 密码认证")
            }
            AuthMode.NONE -> requireType(1, "服务器要求认证，无法以无密码方式连接")
            AuthMode.AUTO -> {
                if (30 in types && credentials.username.isNotBlank() && credentials.password.isNotBlank()) {
                    30
                } else if (2 in types && credentials.password.isNotBlank()) {
                    2
                } else if (1 in types && credentials.allowNone) {
                    1
                } else if (30 in types) {
                    throw RfbException("这台 Mac 需要登录账户，请填写用户名和密码")
                } else if (2 in types) {
                    throw RfbException("这台 Mac 需要密码")
                } else {
                    throw RfbException("服务器没有可用的认证方式（${offered.joinToString()}）")
                }
            }
        }
    }

    private fun readReason(): String {
        val length = input.readInt()
        if (length <= 0) return ""
        if (length > 64 * 1024) throw RfbException("服务器返回了异常的错误信息")
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return decodeText(bytes).trim()
    }

    /** Classic DES challenge/response. */
    private fun authenticateVnc() {
        val challenge = ByteArray(16)
        input.readFully(challenge)
        val response = VncDes.encrypt(challenge, credentials.password)
        output.write(response)
        output.flush()
    }

    /**
     * Apple Remote Desktop authentication (security type 30):
     *  - server sends generator, key length, prime and its DH public key
     *  - client replies with AES-128-ECB(username[64] || password[64]) and its
     *    public key, where the AES key is MD5(shared secret)
     */
    private fun authenticateApple() {
        // The first two bytes are the generator value itself (not a length).
        val generatorValue = input.readUnsignedShort()
        if (generatorValue !in 2..64) throw RfbException("Apple 认证参数异常")

        val keyLength = input.readUnsignedShort()
        if (keyLength !in 16..1024) throw RfbException("Apple 认证密钥长度异常")
        val modulusBytes = ByteArray(keyLength)
        val peerPublicBytes = ByteArray(keyLength)
        input.readFully(modulusBytes)
        input.readFully(peerPublicBytes)

        val prime = BigInteger(1, modulusBytes)
        val generator = BigInteger.valueOf(generatorValue.toLong())
        val peerPublic = BigInteger(1, peerPublicBytes)
        if (prime <= BigInteger.valueOf(3) || generator < BigInteger.valueOf(2)) {
            throw RfbException("Apple 认证参数无效")
        }
        if (peerPublic <= BigInteger.ONE || peerPublic >= prime.subtract(BigInteger.ONE)) {
            throw RfbException("Apple 认证参数无效")
        }

        val privateKey = BigInteger(keyLength * 8, random)
            .mod(prime.subtract(BigInteger.valueOf(3)))
            .add(BigInteger.valueOf(2))
        val publicKey = generator.modPow(privateKey, prime)
        val sharedSecret = peerPublic.modPow(privateKey, prime)
        val sharedBytes = toFixedLength(sharedSecret, keyLength)
        val aesKey = MessageDigest.getInstance("MD5").digest(sharedBytes)

        val plain = ByteArray(128)
        random.nextBytes(plain)
        val usernameBytes = credentials.username.toByteArray(Charsets.UTF_8)
        val passwordBytes = credentials.password.toByteArray(Charsets.UTF_8)
        // libvncclient copies at most 64 bytes per field and only NUL-terminates
        // when the credential fits; trailing bytes stay random.
        val usernameLength = minOf(usernameBytes.size, 64)
        val passwordLength = minOf(passwordBytes.size, 64)
        System.arraycopy(usernameBytes, 0, plain, 0, usernameLength)
        if (usernameLength < 64) plain[usernameLength] = 0
        System.arraycopy(passwordBytes, 0, plain, 64, passwordLength)
        if (passwordLength < 64) plain[64 + passwordLength] = 0

        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"))
        val encrypted = cipher.doFinal(plain)
        if (options.appleVirtualDisplay) ardKeyboardCipher = cipher

        output.write(encrypted)
        output.write(toFixedLength(publicKey, keyLength))
        output.flush()
    }

    private fun toFixedLength(value: BigInteger, length: Int): ByteArray {
        val raw = value.toByteArray()
        val result = ByteArray(length)
        if (raw.size <= length) {
            System.arraycopy(raw, 0, result, length - raw.size, raw.size)
        } else {
            System.arraycopy(raw, raw.size - length, result, 0, length)
        }
        return result
    }

    private fun readServerInit() {
        width = input.readUnsignedShort()
        height = input.readUnsignedShort()
        if (width <= 0 || height <= 0) throw RfbException("服务器屏幕尺寸无效")
        if (width.toLong() * height.toLong() > options.maxPixels) {
            throw RfbException("远程屏幕过大（${width}×${height}），超出本机解码能力")
        }
        skipFully(16) // server pixel format, we override it below
        val nameLength = input.readInt()
        if (nameLength < 0 || nameLength > 1024 * 1024) throw RfbException("桌面名称长度异常")
        val nameBytes = ByteArray(nameLength)
        input.readFully(nameBytes)
        val nameOffset = if (options.appleVirtualDisplay) {
            val capabilityByte = 6 + APPLE_DISPLAY_CONFIGURATION / 8
            val capabilityBit = 1 shl (7 - APPLE_DISPLAY_CONFIGURATION % 8)
            if (nameBytes.size < 22 || nameBytes[capabilityByte].toInt() and capabilityBit == 0) {
                throw RfbException("Mac 未公布虚拟显示器配置能力")
            }
            22
        } else {
            0
        }
        desktopName = decodeText(nameBytes.copyOfRange(nameOffset, nameBytes.size)).trim('\u0000', ' ')
        pixels = IntArray(width * height)
    }

    private fun sendSetPixelFormat() {
        output.writeByte(0) // message type
        output.writeByte(0)
        output.writeByte(0)
        output.writeByte(0)
        output.writeByte(32) // bits per pixel
        output.writeByte(24) // depth
        output.writeByte(0) // little endian
        output.writeByte(1) // true colour
        output.writeShort(255)
        output.writeShort(255)
        output.writeShort(255)
        output.writeByte(16) // red shift
        output.writeByte(8) // green shift
        output.writeByte(0) // blue shift
        output.writeByte(0)
        output.writeByte(0)
        output.writeByte(0)
        output.flush()
    }

    private fun sendSetEncodings() {
        output.writeByte(2)
        output.writeByte(0)
        val encodings = if (options.appleVirtualDisplay) {
            intArrayOf(16, 1, 0, APPLE_DISPLAY_INFO, APPLE_DISPLAY_LAYOUT)
        } else {
            options.encodings
        }
        output.writeShort(encodings.size)
        encodings.forEach { output.writeInt(it) }
        output.flush()
    }

    // ---------------------------------------------------------------------
    // Message loop
    // ---------------------------------------------------------------------

    fun loop() {
        while (!closed) readServerMessage()
    }

    private fun readServerMessage() {
        when (val messageType = input.readUnsignedByte()) {
            0 -> handleFramebufferUpdate()
            1 -> handleSetColourMapEntries()
            2 -> callbacks.onBell()
            3 -> handleServerCutText()
            else -> throw RfbException("收到未知的 RFB 消息类型：$messageType")
        }
    }

    private fun handleSetColourMapEntries() {
        input.readUnsignedByte() // padding
        input.readUnsignedShort() // first colour
        val count = input.readUnsignedShort()
        skipFully(count * 6)
    }

    private fun handleServerCutText() {
        input.readUnsignedByte()
        input.readUnsignedByte()
        input.readUnsignedByte()
        val length = input.readInt()
        if (length < 0 || length > 1024 * 1024) throw RfbException("剪贴板内容过大")
        val bytes = ByteArray(length)
        input.readFully(bytes)
        callbacks.onClipboard(decodeText(bytes).trimEnd('\u0000'))
    }

    private fun handleFramebufferUpdate() {
        // The message type is already here, so idle time before a frame is excluded.
        val started = System.nanoTime()
        input.readUnsignedByte() // padding
        val rectCount = input.readUnsignedShort()
        var dirty: DirtyRect? = null
        var virtualLayoutChanged = false
        var receivedPixels = 0L

        repeat(rectCount) {
            val x = input.readUnsignedShort()
            val y = input.readUnsignedShort()
            val w = input.readUnsignedShort()
            val h = input.readUnsignedShort()
            val encoding = input.readInt()

            when (encoding) {
                0 -> {
                    checkRect(x, y, w, h)
                    decodeRaw(x, y, w, h)
                    receivedPixels += w.toLong() * h
                    dirty = accumulate(dirty, x, y, w, h)
                }
                1 -> {
                    checkRect(x, y, w, h)
                    decodeCopyRect(x, y, w, h)
                    dirty = accumulate(dirty, x, y, w, h)
                }
                16 -> {
                    checkRect(x, y, w, h)
                    decodeZrle(x, y, w, h)
                    receivedPixels += w.toLong() * h
                    dirty = accumulate(dirty, x, y, w, h)
                }
                APPLE_DISPLAY_INFO -> {
                    if (!options.appleVirtualDisplay) throw RfbException("收到未协商的显示信息")
                    skipFully(8)
                    skipFully(input.readUnsignedShort() * 28)
                }
                APPLE_DISPLAY_LAYOUT -> {
                    if (!options.appleVirtualDisplay) throw RfbException("收到未协商的显示布局")
                    val length = input.readUnsignedShort()
                    if (length !in 20..1420) throw RfbException("Mac 显示布局长度异常")
                    val layout = ByteArray(length)
                    input.readFully(layout)
                    val fields = ByteBuffer.wrap(layout)
                    val displayWidth = fields.getShort(6).toInt() and 0xffff
                    val displayHeight = fields.getShort(8).toInt() and 0xffff
                    if (fields.getInt(14) and 1 != 0 && displayWidth > 0 && displayHeight > 0) {
                        virtualLayoutChanged = true
                        if (displayWidth != width || displayHeight != height) {
                            applyResize(displayWidth, displayHeight)
                            // Rectangles before this layout used the previous backing store.
                            dirty = null
                            receivedPixels = 0
                        }
                    }
                }
                -223 -> {
                    if (w > 0 && h > 0) {
                        applyResize(w, h)
                        dirty = DirtyRect(0, 0, w, h)
                    }
                }
                else -> throw RfbException("不支持的图形编码：$encoding")
            }
        }

        val received = System.nanoTime()
        activeFrameReceiveNanos = 0L
        if (options.appleVirtualDisplay) {
            synchronized(displayLock) {
                if (virtualLayoutChanged) {
                    virtualLayoutReceived = true
                    displayResizeInProgress = false
                    fullFramePending = false
                    sendPendingDisplaySize()
                    if (!displayResizeInProgress) {
                        armUpdate(width, height)
                        requestFullFrame()
                    }
                } else if (virtualLayoutReceived && dirty != null) {
                    if (!displayResizeInProgress && !fullFramePending && receivedPixels >= width.toLong() * height / 4) {
                        activeFrameReceiveNanos = received - started
                    }
                    fullFramePending = false
                    sendPendingDisplaySize()
                    // Re-arm the push so the Mac keeps sending updates.
                    if (!displayResizeInProgress) armUpdate(width, height)
                }
            }
        } else {
            sendUpdateRequest(incremental = true)
        }
        if (dirty != null && (!options.appleVirtualDisplay || virtualLayoutReceived)) {
            if (receivedPixels > 0) lastPixelFrameNanos = received
            framesReceived++
            callbacks.onFrame(dirty)
        }
    }

    internal fun requestVirtualDisplaySize(width: Int, height: Int) {
        if (!options.appleVirtualDisplay || width <= 0 || height <= 0) return
        val size = width.coerceIn(800, 3840) to height.coerceIn(600, 3840)
        synchronized(displayLock) {
            requestedDisplaySize = size
            sendPendingDisplaySize()
        }
    }

    private fun armUpdate(width: Int, height: Int) {
        writeMessage { writeAppleUpdateArming(width, height) }
        // Arming repeats for every pixel frame; log at most once per second so
        // the session ring buffer keeps the input-latency entries.
        val now = System.nanoTime()
        if (lastArmDiagnosticNanos == 0L || now - lastArmDiagnosticNanos >= 1_000_000_000L) {
            lastArmDiagnosticNanos = now
            onDiagnostic?.invoke("Apple arming ${width}×${height}")
        }
    }

    private fun sendPendingDisplaySize() {
        val size = requestedDisplaySize ?: return
        if (!virtualLayoutReceived || displayResizeInProgress || fullFramePending ||
            size == lastRequestedDisplaySize || size == (width to height)
        ) return
        lastRequestedDisplaySize = size
        displayResizeInProgress = true
        writeMessage {
            // Remove any old-size push region before the Mac shrinks the framebuffer.
            writeAppleUpdateArming(1, 1)
            writeAppleDisplayConfiguration(size.first, size.second, dynamic = true)
        }
        onDiagnostic?.invoke("Apple 显示配置 ${size.first}×${size.second} 动态")
    }

    private fun accumulate(current: DirtyRect?, x: Int, y: Int, w: Int, h: Int): DirtyRect {
        val rect = DirtyRect(x, y, w, h)
        return current?.union(rect) ?: rect
    }

    private fun checkRect(x: Int, y: Int, w: Int, h: Int) {
        if (x < 0 || y < 0 || w < 0 || h < 0 ||
            x + w > width || y + h > height
        ) {
            throw RfbException("服务器发来越界的矩形（$x,$y ${w}×$h）")
        }
    }

    private fun applyResize(newWidth: Int, newHeight: Int) {
        if (newWidth <= 0 || newHeight <= 0) return
        if (newWidth.toLong() * newHeight.toLong() > options.maxPixels) {
            throw RfbException("远程屏幕过大（${newWidth}×${newHeight}）")
        }
        synchronized(pixelsLock) {
            width = newWidth
            height = newHeight
            pixels = IntArray(newWidth * newHeight)
        }
        callbacks.onResize(newWidth, newHeight)
    }

    // ---------------------------------------------------------------------
    // Encodings
    // ---------------------------------------------------------------------

    private fun decodeRaw(x: Int, y: Int, w: Int, h: Int) {
        val count = w * h
        val byteCount = count * 4
        val bytes = bytesFor(byteCount)
        input.readFully(bytes, 0, byteCount)
        val ints = intsFor(count)
        ByteBuffer.wrap(bytes, 0, byteCount)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asIntBuffer()
            .get(ints, 0, count)

        var src = 0
        for (row in 0 until h) {
            var dst = (y + row) * width + x
            for (col in 0 until w) {
                pixels[dst++] = ints[src++] or 0xFF000000.toInt()
            }
        }
    }

    private fun decodeCopyRect(x: Int, y: Int, w: Int, h: Int) {
        val srcX = input.readUnsignedShort()
        val srcY = input.readUnsignedShort()
        if (srcX + w > width || srcY + h > height) {
            throw RfbException("CopyRect 源区域越界")
        }
        val temp = IntArray(w * h)
        for (row in 0 until h) {
            System.arraycopy(pixels, (srcY + row) * width + srcX, temp, row * w, w)
        }
        for (row in 0 until h) {
            System.arraycopy(temp, row * w, pixels, (y + row) * width + x, w)
        }
    }

    private fun decodeZrle(x: Int, y: Int, w: Int, h: Int) {
        val compressedLength = input.readInt()
        if (compressedLength < 0 || compressedLength > 64 * 1024 * 1024) {
            throw RfbException("ZRLE 数据长度异常")
        }
        val compressed = bytesFor(compressedLength)
        input.readFully(compressed, 0, compressedLength)

        val inflater = ensureInflater()
        inflater.setInput(compressed, 0, compressedLength)
        val maxOutput = w.toLong() * h.toLong() * 5 + 65536
        val out = ByteArrayOutputStream(minOf(maxOutput, 512L * 1024).toInt())
        var stalled = 0
        while (true) {
            val produced = try {
                inflater.inflate(scratchInflated)
            } catch (e: DataFormatException) {
                throw RfbException("ZRLE 解压失败", e)
            }
            if (produced > 0) {
                out.write(scratchInflated, 0, produced)
                if (out.size().toLong() > maxOutput) throw RfbException("ZRLE 解压数据过大")
                stalled = 0
                continue
            }
            if (inflater.needsDictionary()) throw RfbException("ZRLE 解压需要字典")
            if (inflater.needsInput() || inflater.finished()) break
            if (++stalled > 2) break
        }
        if (inflater.finished()) {
            inflater.end()
            this.inflater = null
        }

        ZrleDecoder(out.toByteArray()).decodeInto(pixels, width, x, y, w, h)
    }

    private fun ensureInflater(): Inflater {
        inflater?.let { return it }
        return Inflater().also { inflater = it }
    }

    private fun bytesFor(size: Int): ByteArray {
        if (scratchBytes.size < size) scratchBytes = ByteArray(size)
        return scratchBytes
    }

    private fun intsFor(size: Int): IntArray {
        if (scratchInts.size < size) scratchInts = IntArray(size)
        return scratchInts
    }

    // ---------------------------------------------------------------------
    // Client -> server messages
    // ---------------------------------------------------------------------

    private fun sendUpdateRequest(incremental: Boolean) {
        if (width <= 0 || height <= 0) return
        writeMessage {
            writeByte(3)
            writeByte(if (incremental) 1 else 0)
            writeShort(0)
            writeShort(0)
            writeShort(width)
            writeShort(height)
        }
    }

    fun requestFullFrame() {
        if (options.appleVirtualDisplay) {
            synchronized(displayLock) {
                if (!virtualLayoutReceived || displayResizeInProgress || fullFramePending) return
                fullFramePending = true
                sendUpdateRequest(incremental = false)
            }
        } else {
            sendUpdateRequest(incremental = false)
        }
    }

    fun sendPointerEvent(x: Int, y: Int, buttonMask: Int) {
        if (width <= 0 || height <= 0) return
        val px = x.coerceIn(0, width - 1)
        val py = y.coerceIn(0, height - 1)
        writeMessage {
            writeByte(5)
            val mask = if (options.appleVirtualDisplay) {
                (buttonMask and 6.inv()) or ((buttonMask and 2) shl 1) or ((buttonMask and 4) shr 1)
            } else {
                buttonMask
            }
            writeByte(mask and 0xff)
            writeShort(px)
            writeShort(py)
        }
    }

    fun sendKeyEvent(keysym: Int, down: Boolean) {
        writeMessage { writeKeyEvent(keysym, down) }
    }

    internal fun sendKeyPresses(keysyms: IntArray, count: Int) {
        writeMessage {
            repeat(count) { index ->
                writeKeyEvent(keysyms[index], down = true)
                writeKeyEvent(keysyms[index], down = false)
            }
        }
    }

    private fun DataOutputStream.writeKeyEvent(keysym: Int, down: Boolean) {
        val key = if (options.appleVirtualDisplay && keysym in 0xffe9..0xffea) keysym - 2 else keysym
        val cipher = ardKeyboardCipher
        if (cipher == null) {
            writeByte(4)
            writeByte(if (down) 1 else 0)
            writeShort(0)
            writeInt(key)
        } else {
            val timestamp = (System.nanoTime() / 1000).toInt().takeUnless { it == 0 } ?: 1
            val event = ByteBuffer.allocate(16)
                .put(0xff.toByte())
                .put(if (down) 1 else 0)
                .putInt(key)
                .putInt(timestamp)
            writeByte(0x10)
            writeByte(0)
            write(cipher.doFinal(event.array()))
        }
    }

    fun setViewOnly(viewOnly: Boolean) {
        if (!isAppleServer) return
        writeMessage {
            writeByte(0x0a)
            writeShort(0)
            writeByte(if (viewOnly) 0 else 1)
        }
    }

    fun sendClientCutText(text: String) {
        if (options.appleVirtualDisplay) {
            val message = applePasteboardMessage(text.take(128 * 1024))
            writeMessage { write(message) }
            return
        }
        val bytes = text.toByteArray(Charsets.UTF_8)
        val length = minOf(bytes.size, 512 * 1024)
        writeMessage {
            writeByte(6)
            writeByte(0)
            writeByte(0)
            writeByte(0)
            writeInt(length)
            write(bytes, 0, length)
        }
    }

    private inline fun writeMessage(block: DataOutputStream.() -> Unit) {
        synchronized(writeLock) {
            if (closed) throw EOFException("RFB connection is closed")
            output.block()
            output.flush()
        }
    }

    // ---------------------------------------------------------------------
    // Framebuffer access (thread safe for the UI copy)
    // ---------------------------------------------------------------------

    fun readRegion(x: Int, y: Int, w: Int, h: Int, out: IntArray) {
        if (w <= 0 || h <= 0) return
        synchronized(pixelsLock) {
            if (x < 0 || y < 0 || x + w > width || y + h > height) return
            if (out.size < w * h) throw IllegalArgumentException("输出缓冲区太小")
            for (row in 0 until h) {
                System.arraycopy(pixels, (y + row) * width + x, out, row * w, w)
            }
        }
    }

    fun pixelAt(x: Int, y: Int): Int = synchronized(pixelsLock) {
        if (x < 0 || y < 0 || x >= width || y >= height) 0 else pixels[y * width + x]
    }

    fun skipFully(count: Int) {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining.toLong())
            if (skipped > 0) {
                remaining -= skipped.toInt()
            } else {
                if (input.read() < 0) throw EOFException()
                remaining--
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        try {
            input.close()
        } catch (_: Exception) {
        }
        try {
            output.close()
        } catch (_: Exception) {
        }
        try {
            inflater?.end()
        } catch (_: Exception) {
        }
        inflater = null
    }

    val isClosed: Boolean get() = closed

    private fun decodeText(bytes: ByteArray): String {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
        return try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            String(bytes, Charsets.ISO_8859_1)
        }
    }
}
