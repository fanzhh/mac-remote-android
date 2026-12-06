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
