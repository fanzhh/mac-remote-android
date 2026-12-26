package com.fanzhh.screenport.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.math.BigInteger
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicReference
import java.util.zip.Deflater
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class RfbClientTest {

    private class RecordingCallbacks : RfbCallbacks {
        var connectedWidth = -1
        var connectedHeight = -1
        var name = ""
        var clipboard: String? = null
        var frames = 0
        val callbackThreads = mutableSetOf<String>()

        override fun onConnected(desktopName: String, width: Int, height: Int) {
            name = desktopName
            connectedWidth = width
            connectedHeight = height
        }

        override fun onFrame(dirty: DirtyRect?) {
            frames++
        }

        override fun onClipboard(text: String) {
            clipboard = text
        }
    }

    @Test
    fun vncAuthThenRawFrameAndClipboard() {
        val password = "secret123"
        val clipboardText = "你好，Mac"
        val width = 4
        val height = 3
        val expected = IntArray(width * height)
        val failure = AtomicReference<Throwable?>(null)
        val serverSocket = ServerSocket(0)

        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 8000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

                        output.write("RFB 003.008\n".toByteArray())
                        output.flush()
                        val version = ByteArray(12)
                        input.readFully(version)
                        assertEquals("RFB 003.008\n", String(version))

                        // Offer VNC password and Apple auth; client has no username so picks VNC.
                        output.writeByte(2)
                        output.writeByte(2)
                        output.writeByte(30)
                        output.flush()
                        assertEquals(2, input.readUnsignedByte())

                        val challenge = ByteArray(16) { (it * 7 + 3).toByte() }
                        output.write(challenge)
                        output.flush()
                        val response = ByteArray(16)
                        input.readFully(response)
                        assertArrayEquals(VncDes.encrypt(challenge, password), response)

                        output.writeInt(0)
                        output.flush()
                        assertEquals(1, input.readUnsignedByte())

                        output.writeShort(width)
                        output.writeShort(height)
                        output.write(ByteArray(16))
                        val name = "Test Mac".toByteArray()
                        output.writeInt(name.size)
                        output.write(name)
                        output.flush()

                        readUntilUpdateRequest(input)

                        output.writeByte(0) // FramebufferUpdate
                        output.writeByte(0) // padding
                        output.writeShort(1)
                        output.writeShort(0)
                        output.writeShort(0)
                        output.writeShort(width)
                        output.writeShort(height)
                        output.writeInt(0) // Raw
                        for (y in 0 until height) {
                            for (x in 0 until width) {
                                val index = y * width + x
                                val r = 20 * index
                                val g = 255 - 10 * index
                                val b = 5 * index
                                expected[index] = 0xFF000000.toInt() or (r shl 16) or (g shl 8) or b
                                output.writeByte(b)
                                output.writeByte(g)
                                output.writeByte(r)
                                output.writeByte(0)
                            }
                        }

                        val clip = clipboardText.toByteArray(Charsets.UTF_8)
                        output.writeByte(3) // ServerCutText
                        output.writeByte(0)
                        output.writeByte(0)
                        output.writeByte(0)
                        output.writeInt(clip.size)
                        output.write(clip)
                        output.flush()
                        Thread.sleep(300)
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val socket = Socket("127.0.0.1", serverSocket.localPort)
        socket.soTimeout = 8000
        val callbacks = RecordingCallbacks()
        val client = RfbClient(
            socket.getInputStream(),
            socket.getOutputStream(),
            Credentials(password = password),
            callbacks,
        )

        try {
            client.connect()
            assertEquals(width, callbacks.connectedWidth)
            assertEquals(height, callbacks.connectedHeight)
            assertEquals("Test Mac", callbacks.name)
            assertEquals("VNC 密码", client.lastAuthMethod)

            // Server closes after the update; loop ends with EOF.
            runCatching { client.loop() }
            assertEquals(1, callbacks.frames)
            assertEquals(clipboardText, callbacks.clipboard)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    assertEquals(
                        "pixel $x,$y",
                        expected[y * width + x],
                        client.pixelAt(x, y),
                    )
                }
            }
        } finally {
            client.close()
            serverThread.join(8000)
        }

        failure.get()?.let { throw AssertionError(it) }
    }

    @Test
    fun appleArdAuthCarriesUsernameAndPassword() {
        val username = "alice"
        val password = "p@ss"
        val failure = AtomicReference<Throwable?>(null)
        val serverSocket = ServerSocket(0)
        val random = SecureRandom()
        val prime = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
        val generator = BigInteger.valueOf(2)
        val keyLength = 32

        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 8000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

                        output.write("RFB 003.008\n".toByteArray())
                        output.flush()
                        val version = ByteArray(12)
                        input.readFully(version)
                        assertEquals("RFB 003.008\n", String(version))

                        output.writeByte(1)
                        output.writeByte(30)
                        output.flush()
                        assertEquals(30, input.readUnsignedByte())

                        val serverPrivate = BigInteger(200, random).max(BigInteger.valueOf(2))
                        val serverPublic = generator.modPow(serverPrivate, prime)
                        output.writeShort(2) // generator value
                        output.writeShort(keyLength)
                        output.write(fixed(prime, keyLength))
                        output.write(fixed(serverPublic, keyLength))
                        output.flush()

                        val cipherText = ByteArray(128)
                        val clientPublicBytes = ByteArray(keyLength)
                        input.readFully(cipherText)
                        input.readFully(clientPublicBytes)
                        val shared = BigInteger(1, clientPublicBytes).modPow(serverPrivate, prime)
                        val aesKey = MessageDigest.getInstance("MD5").digest(fixed(shared, keyLength))
                        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
                        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"))
                        val plain = cipher.doFinal(cipherText)
                        assertEquals(username, String(plain, 0, username.length))
                        assertEquals(0, plain[username.length].toInt())
                        assertEquals(password, String(plain, 64, password.length))
                        assertEquals(0, plain[64 + password.length].toInt())

                        output.writeInt(0)
                        output.flush()
                        assertEquals(1, input.readUnsignedByte())

                        output.writeShort(2)
                        output.writeShort(2)
                        output.write(ByteArray(16))
                        output.writeInt(0)
                        output.flush()
                        Thread.sleep(300)
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val socket = Socket("127.0.0.1", serverSocket.localPort)
        socket.soTimeout = 8000
        val client = RfbClient(
            socket.getInputStream(),
            socket.getOutputStream(),
            Credentials(username = username, password = password, authMode = AuthMode.MAC_ACCOUNT),
            RecordingCallbacks(),
        )
        try {
            client.connect()
            assertEquals("Mac 登录账户", client.lastAuthMethod)
            assertEquals(2, client.width)
            assertEquals(2, client.height)
        } finally {
            client.close()
            serverThread.join(8000)
        }

        failure.get()?.let { throw AssertionError(it) }
    }

    @Test
    fun zrleFrameIsInflatedAndDecoded() {
        val failure = AtomicReference<Throwable?>(null)
        val serverSocket = ServerSocket(0)
        val color = 0x336699

        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 8000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

                        output.write("RFB 003.008\n".toByteArray())
                        output.flush()
                        input.readFully(ByteArray(12))

                        output.writeByte(1)
                        output.writeByte(1) // None
                        output.flush()
                        assertEquals(1, input.readUnsignedByte())
                        output.writeInt(0) // SecurityResult
                        output.flush()
                        assertEquals(1, input.readUnsignedByte())

                        output.writeShort(2)
                        output.writeShort(2)
                        output.write(ByteArray(16))
                        output.writeInt(0)
                        output.flush()
                        readUntilUpdateRequest(input)

                        val tile = byteArrayOf(
                            1,
                            (color and 0xFF).toByte(),
                            ((color shr 8) and 0xFF).toByte(),
                            ((color shr 16) and 0xFF).toByte(),
                        )
                        val compressed = deflate(tile)

                        output.writeByte(0)
                        output.writeByte(0)
                        output.writeShort(1)
                        output.writeShort(0)
                        output.writeShort(0)
                        output.writeShort(2)
                        output.writeShort(2)
                        output.writeInt(16) // ZRLE
                        output.writeInt(compressed.size)
                        output.write(compressed)
                        output.flush()
                        Thread.sleep(300)
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val socket = Socket("127.0.0.1", serverSocket.localPort)
        socket.soTimeout = 8000
        val callbacks = RecordingCallbacks()
        val client = RfbClient(
            socket.getInputStream(),
            socket.getOutputStream(),
            Credentials(authMode = AuthMode.NONE),
            callbacks,
        )
        try {
            client.connect()
            assertEquals("无认证", client.lastAuthMethod)
            runCatching { client.loop() }
            assertEquals(1, callbacks.frames)
            assertEquals(0xFF336699.toInt(), client.pixelAt(0, 0))
            assertEquals(0xFF336699.toInt(), client.pixelAt(1, 1))
        } finally {
            client.close()
            serverThread.join(8000)
        }

        failure.get()?.let { throw AssertionError(it) }
    }

    @Test
    fun rgb565RawFrameAndBatchedInputWireSequence() {
        val failure = AtomicReference<Throwable?>(null)
        val serverSocket = ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())
        val receivedPointers = mutableListOf<Triple<Int, Int, Int>>()
        val receivedKeys = mutableListOf<Pair<Boolean, Int>>()

        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 8000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

                        output.write("RFB 003.008\n".toByteArray())
                        output.flush()
                        input.readFully(ByteArray(12))
                        output.writeByte(1); output.writeByte(1); output.flush()
                        assertEquals(1, input.readUnsignedByte())
                        output.writeInt(0); output.flush()
                        assertEquals(1, input.readUnsignedByte())

                        output.writeShort(10); output.writeShort(10)
                        output.write(ByteArray(16))
                        output.writeInt(0); output.flush()

                        // Verify SetPixelFormat announces 16-bit RGB565.
                        assertEquals(0, input.readUnsignedByte())
                        input.skipBytes(3)
                        assertEquals(16, input.readUnsignedByte()) // bpp
                        assertEquals(16, input.readUnsignedByte()) // depth
                        assertEquals(0, input.readUnsignedByte())  // little endian
                        assertEquals(1, input.readUnsignedByte())  // true colour
                        assertEquals(31, input.readUnsignedShort())
                        assertEquals(63, input.readUnsignedShort())
                        assertEquals(31, input.readUnsignedShort())
                        assertEquals(11, input.readUnsignedByte())
                        assertEquals(5, input.readUnsignedByte())
                        assertEquals(0, input.readUnsignedByte())
                        input.skipBytes(3)

                        readUntilUpdateRequest(input)

                        // Send a 2x1 Raw 16-bit RGB565 update: red (0xF800) + blue (0x001F).
                        output.writeByte(0); output.writeByte(0); output.writeShort(1)
                        output.writeShort(0); output.writeShort(0); output.writeShort(2); output.writeShort(1)
                        output.writeInt(0)
                        output.writeByte(0x00); output.writeByte(0xF8)
                        output.writeByte(0x1F); output.writeByte(0x00)
                        output.flush()

                        // Read batched pointer down + scroll ticks + key combo.
                        while (receivedKeys.size < 4 || receivedPointers.size < 6) {
                            when (val type = input.readUnsignedByte()) {
                                3 -> input.skipBytes(9)
                                4 -> {
                                    val down = input.readUnsignedByte() != 0
                                    input.skipBytes(2)
                                    val key = input.readInt()
                                    receivedKeys += down to key
                                }
                                5 -> {
                                    val mask = input.readUnsignedByte()
                                    val px = input.readUnsignedShort()
                                    val py = input.readUnsignedShort()
                                    receivedPointers += Triple(mask, px, py)
                                }
                                else -> throw AssertionError("unexpected client message $type")
                            }
                        }
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val socket = Socket("127.0.0.1", serverSocket.localPort)
        socket.soTimeout = 8000
        val callbacks = RecordingCallbacks()
        val client = RfbClient(
            socket.getInputStream(),
            socket.getOutputStream(),
            Credentials(authMode = AuthMode.NONE),
            callbacks,
            RfbOptions(initialPixelFormat = RfbPixelFormat.RGB565_16),
        )
        try {
            client.connect()
            client.sendPointerDown(4, 5, 1, moveFirst = true)
            client.sendScrollTicks(4, 5, 8, 2)
            client.sendKeyCombo(listOf(X11Keys.META_L), 'v'.code)
            runCatching { client.loop() }
            assertEquals(0xFFFF0000.toInt(), client.pixelAt(0, 0))
            assertEquals(0xFF0000FF.toInt(), client.pixelAt(1, 0))
        } finally {
            client.close()
            serverThread.join(8000)
        }

        failure.get()?.let { throw AssertionError(it) }
        assertEquals(
            listOf(
                Triple(0, 4, 5),
                Triple(1, 4, 5),
                Triple(8, 4, 5),
                Triple(0, 4, 5),
                Triple(8, 4, 5),
                Triple(0, 4, 5),
            ),
            receivedPointers,
        )
        assertEquals(
            listOf(
                true to X11Keys.META_L,
                true to 'v'.code,
                false to 'v'.code,
                false to X11Keys.META_L,
            ),
            receivedKeys,
        )
    }

    @Test
    fun adaptiveStandardRfbStepsDownTo16BitAfterSlowFrame() {
        val failure = AtomicReference<Throwable?>(null)
        val serverSocket = ServerSocket(0, 1, java.net.InetAddress.getLoopbackAddress())
        val negotiatedBpps = mutableListOf<Int>()

        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 8000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))

                        output.write("RFB 003.008\n".toByteArray())
                        output.flush()
                        input.readFully(ByteArray(12))
                        output.writeByte(1); output.writeByte(1); output.flush()
                        assertEquals(1, input.readUnsignedByte())
                        output.writeInt(0); output.flush()
                        assertEquals(1, input.readUnsignedByte())

                        output.writeShort(4); output.writeShort(4)
                        output.write(ByteArray(16))
                        output.writeInt(0); output.flush()

                        // Initial SetPixelFormat (32-bit) + SetEncodings + UpdateRequest.
                        assertEquals(0, input.readUnsignedByte())
                        input.skipBytes(3)
                        negotiatedBpps += input.readUnsignedByte()
                        input.skipBytes(15)
                        readUntilUpdateRequest(input)

                        // Stream a full 4x4 Raw 32-bit frame slowly (>500ms) to trigger step-down.
                        output.writeByte(0); output.writeByte(0); output.writeShort(1)
                        output.writeShort(0); output.writeShort(0); output.writeShort(4); output.writeShort(4)
                        output.writeInt(0)
                        output.flush()
                        Thread.sleep(560)
                        output.write(ByteArray(4 * 4 * 4))
                        output.flush()

                        // Next message before the incremental UpdateRequest must be SetPixelFormat(16-bit).
                        assertEquals(0, input.readUnsignedByte())
                        input.skipBytes(3)
                        negotiatedBpps += input.readUnsignedByte()
                        input.skipBytes(15)
                        assertEquals(3, input.readUnsignedByte())
                        assertEquals(1, input.readUnsignedByte()) // incremental
                        input.skipBytes(8)

                        // Send a 16-bit Raw frame to prove the client immediately decodes in 16-bit.
                        output.writeByte(0); output.writeByte(0); output.writeShort(1)
                        output.writeShort(0); output.writeShort(0); output.writeShort(1); output.writeShort(1)
                        output.writeInt(0)
                        output.writeByte(0xE0); output.writeByte(0x07) // green
                        output.flush()
                        Thread.sleep(100)
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val socket = Socket("127.0.0.1", serverSocket.localPort)
        socket.soTimeout = 8000
        val client = RfbClient(
            socket.getInputStream(),
            socket.getOutputStream(),
            Credentials(authMode = AuthMode.NONE),
            RecordingCallbacks(),
            RfbOptions(initialPixelFormat = RfbPixelFormat.TRUE_COLOR_32, adaptivePixelFormat = true),
        )
        try {
            client.connect()
            runCatching { client.loop() }
            assertEquals(RfbPixelFormat.RGB565_16, client.currentPixelFormat)
            assertEquals(0xFF00FF00.toInt(), client.pixelAt(0, 0))
        } finally {
            client.close()
            serverThread.join(8000)
        }

        failure.get()?.let { throw AssertionError(it) }
        assertEquals(listOf(32, 16), negotiatedBpps)
    }

    @Test
    fun appleDisplayConfigurationWritesLogicalHalfSizeForDynamicHiDpi() {
        val hiDpiOut = ByteArrayOutputStream()
        DataOutputStream(hiDpiOut).writeAppleDisplayConfiguration(1600, 3556, dynamic = true, hiDpi = true)
        val hiDpiBytes = ByteBuffer.wrap(hiDpiOut.toByteArray())
        assertEquals(APPLE_DISPLAY_CONFIGURATION, hiDpiBytes.get(0).toInt() and 0xff)
        val payloadOffset = 4 // type(1) + pad(1) + length(2)
        assertEquals(1, hiDpiBytes.getInt(payloadOffset + 130)) // dynamic flag
        assertEquals(1600, hiDpiBytes.getInt(payloadOffset + 164)) // backing width
        assertEquals(3556, hiDpiBytes.getInt(payloadOffset + 168)) // backing height
        assertEquals(800, hiDpiBytes.getInt(payloadOffset + 172)) // logical width (2x HiDPI)
        assertEquals(1778, hiDpiBytes.getInt(payloadOffset + 176)) // logical height (2x HiDPI)

        val standardOut = ByteArrayOutputStream()
        DataOutputStream(standardOut).writeAppleDisplayConfiguration(800, 1778, dynamic = true, hiDpi = false)
        val standardBytes = ByteBuffer.wrap(standardOut.toByteArray())
        assertEquals(800, standardBytes.getInt(payloadOffset + 164))
        assertEquals(1778, standardBytes.getInt(payloadOffset + 168))
        assertEquals(800, standardBytes.getInt(payloadOffset + 172))
        assertEquals(1778, standardBytes.getInt(payloadOffset + 176))
    }

    @Test
    fun defaultMaxPixelsCovers6kAnd8kDesktops() {
        val defaults = RfbOptions()
        assertTrue(defaults.maxPixels >= 6016 * 3384)
        assertTrue(defaults.maxPixels >= 7680 * 4320)
    }

    @Test
    fun standardSessionRejectsDesktopExceedingMaxPixels() {
        val serverSocket = ServerSocket(0)
        val failure = AtomicReference<Throwable?>(null)
        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                        output.write("RFB 003.008\n".toByteArray())
                        output.flush()
                        input.readFully(ByteArray(12))
                        output.writeByte(1)
                        output.writeByte(1) // None auth
                        output.flush()
                        assertEquals(1, input.readUnsignedByte())
                        output.writeInt(0) // SecurityResult OK
                        output.flush()
                        assertEquals(1, input.readUnsignedByte()) // ClientInit
                        output.writeShort(4000)
                        output.writeShort(3000)
                        output.write(ByteArray(16))
                        output.writeInt(3)
                        output.write("Mac".toByteArray())
                        output.flush()
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.start()

        Socket("127.0.0.1", serverSocket.localPort).use { socket ->
            socket.soTimeout = 5000
            val client = RfbClient(
                rawInput = socket.getInputStream(),
                rawOutput = socket.getOutputStream(),
                credentials = Credentials(authMode = AuthMode.NONE, allowNone = true),
                callbacks = RecordingCallbacks(),
                options = RfbOptions(maxPixels = 1_000_000),
            )
            var thrown: RfbException? = null
            try {
                client.connect()
            } catch (e: RfbException) {
                thrown = e
            } finally {
                client.close()
            }
            assertNotNull(thrown)
            assertTrue(thrown!!.message!!.contains("远程屏幕过大"))
        }
        serverThread.join(5000)
        failure.get()?.let { throw AssertionError(it) }
    }

    @Test
    fun virtualDisplayAllowsOversizedInitialPhysicalDesktopBeforeLayoutSwitch() {
        val username = "macuser"
        val password = "secret"
        val random = SecureRandom()
        val prime = BigInteger.probablePrime(256, random)
        val generator = BigInteger.valueOf(2)
        val keyLength = 32
        val serverSocket = ServerSocket(0)
        val failure = AtomicReference<Throwable?>(null)
        val serverThread = Thread {
            try {
                serverSocket.use { server ->
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream()))
                        output.write("RFB 003.889\n".toByteArray())
                        output.flush()
                        input.readFully(ByteArray(12))
                        output.writeByte(1)
                        output.writeByte(30) // Apple DH auth
                        output.flush()
                        assertEquals(30, input.readUnsignedByte())

                        val serverPrivate = BigInteger(200, random).max(BigInteger.valueOf(2))
                        val serverPublic = generator.modPow(serverPrivate, prime)
                        output.writeShort(2)
                        output.writeShort(keyLength)
                        output.write(fixed(prime, keyLength))
                        output.write(fixed(serverPublic, keyLength))
                        output.flush()

                        val cipherText = ByteArray(128)
                        val clientPublicBytes = ByteArray(keyLength)
                        input.readFully(cipherText)
                        input.readFully(clientPublicBytes)

                        output.writeInt(0) // SecurityResult OK
                        output.flush()
                        assertEquals(0x81, input.readUnsignedByte()) // ClientInit virtual display

                        // Physical desktop exceeds maxPixels (8000x5000 = 40M > 2M), but virtual
                        // display immediately negotiates down to 1600x1200.
                        output.writeShort(8000)
                        output.writeShort(5000)
                        output.write(ByteArray(16))
                        val capabilityBytes = ByteArray(22)
                        val capByteIndex = 6 + APPLE_DISPLAY_CONFIGURATION / 8
                        val capBit = 1 shl (7 - APPLE_DISPLAY_CONFIGURATION % 8)
                        capabilityBytes[capByteIndex] = capBit.toByte()
                        val name = "Mac".toByteArray()
                        output.writeInt(capabilityBytes.size + name.size)
                        output.write(capabilityBytes)
                        output.write(name)
                        output.flush()

                        // Expect initial Apple display config + SetPixelFormat + SetEncodings, then send layout.
                        while (true) {
                            when (val msgType = input.readUnsignedByte()) {
                                0 -> input.skipBytes(19)
                                2 -> {
                                    input.readUnsignedByte()
                                    val count = input.readUnsignedShort()
                                    repeat(count) { input.readInt() }
                                }
                                4 -> input.skipBytes(7)
                                5 -> input.skipBytes(7)
                                APPLE_DISPLAY_CONFIGURATION -> {
                                    input.readUnsignedByte()
                                    val len = input.readUnsignedShort()
                                    input.skipBytes(len)
                                    break
                                }
                                else -> throw AssertionError("unexpected client message $msgType")
                            }
                        }

                        // Send FramebufferUpdate with APPLE_DISPLAY_LAYOUT = 1600x1200.
                        output.writeByte(0)
                        output.writeByte(0)
                        output.writeShort(1)
                        output.writeShort(0)
                        output.writeShort(0)
                        output.writeShort(0)
                        output.writeShort(0)
                        output.writeInt(APPLE_DISPLAY_LAYOUT)
                        output.writeShort(20)
                        val layout = ByteBuffer.allocate(20)
                        layout.putShort(6, 1600.toShort())
                        layout.putShort(8, 1200.toShort())
                        layout.putInt(14, 1)
                        output.write(layout.array())
                        output.flush()
                        Thread.sleep(300)
                    }
                }
            } catch (t: Throwable) {
                failure.set(t)
            }
        }
        serverThread.start()

        val callbacks = RecordingCallbacks()
        Socket("127.0.0.1", serverSocket.localPort).use { socket ->
            socket.soTimeout = 5000
            val client = RfbClient(
                rawInput = socket.getInputStream(),
                rawOutput = socket.getOutputStream(),
                credentials = Credentials(username = username, password = password, authMode = AuthMode.MAC_ACCOUNT),
                callbacks = callbacks,
                options = RfbOptions(
                    maxPixels = 2_000_000,
                    appleVirtualDisplay = true,
                ),
            )
            client.connect()
            client.close()
        }
        serverThread.join(5000)
        failure.get()?.let { throw AssertionError(it) }
        assertEquals(1600, callbacks.connectedWidth)
        assertEquals(1200, callbacks.connectedHeight)
    }

    private fun readUntilUpdateRequest(input: DataInputStream) {
        var sawRequest = false
        while (!sawRequest) {
            when (val type = input.readUnsignedByte()) {
                0 -> input.skipBytes(19)
                2 -> {
                    input.readUnsignedByte()
                    val count = input.readUnsignedShort()
                    repeat(count) { input.readInt() }
                }
                3 -> {
                    input.readUnsignedByte()
                    input.skipBytes(8)
                    sawRequest = true
                }
                else -> throw AssertionError("unexpected client message $type")
            }
        }
    }

    private fun fixed(value: BigInteger, length: Int): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(length)
        if (raw.size <= length) {
            System.arraycopy(raw, 0, out, length - raw.size, raw.size)
        } else {
            System.arraycopy(raw, raw.size - length, out, 0, length)
        }
        return out
    }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) {
            val n = deflater.deflate(buffer)
            out.write(buffer, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }
}
