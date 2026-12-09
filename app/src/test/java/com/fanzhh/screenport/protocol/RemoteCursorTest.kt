package com.fanzhh.screenport.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class RemoteCursorTest {

    @Test
    fun classifiesMacOsIBeam1xAnd2xAsIBeam() {
        val w = 9
        val h = 19
        val argb = IntArray(w * h)
        // Top & bottom serif bars (rows 0..1 and 17..18)
        for (y in listOf(0, 1, 17, 18)) {
            for (x in 0 until w) argb[y * w + x] = 0xFF000000.toInt()
        }
        // Thin vertical stem (3px wide including white halo)
        for (y in 2..16) {
            for (x in 3..5) argb[y * w + x] = 0xFF000000.toInt()
        }
        assertEquals(RemoteCursorKind.IBEAM, classifyRemoteCursor(argb, w, h, hotspotX = 4, hotspotY = 9))

        // 2x Retina I-beam (18x38)
        val w2 = 18
        val h2 = 38
        val argb2 = IntArray(w2 * h2)
        for (y in listOf(0, 1, 2, 3, 34, 35, 36, 37)) {
            for (x in 0 until w2) argb2[y * w2 + x] = 0xFFFFFFFF.toInt()
        }
        for (y in 4..33) {
            for (x in 7..10) argb2[y * w2 + x] = 0xFF000000.toInt()
        }
        assertEquals(RemoteCursorKind.IBEAM, classifyRemoteCursor(argb2, w2, h2, hotspotX = 9, hotspotY = 19))
    }

    @Test
    fun rejectsStandardArrowAndResizeCursorsFromIBeam() {
        // 1. Standard arrow cursor (top-left hotspot, triangular body)
        val aw = 14
        val ah = 20
        val arrow = IntArray(aw * ah)
        for (y in 0 until ah) {
            val span = minOf(aw, y + 1)
            for (x in 0 until span) arrow[y * aw + x] = 0xFFFFFFFF.toInt()
        }
        assertEquals(RemoteCursorKind.ARROW, classifyRemoteCursor(arrow, aw, ah, hotspotX = 0, hotspotY = 0))

        // 2. Vertical resize cursor ↕ (pointed arrowheads: tip row is 1px wide, widens inward)
        val vw = 11
        val vh = 21
        val vResize = IntArray(vw * vh)
        // Top arrowhead (rows 0..4)
        for (row in 0..4) {
            for (x in (5 - row)..(5 + row)) vResize[row * vw + x] = 0xFF000000.toInt()
        }
        // Stem (rows 5..15)
        for (row in 5..15) {
            for (x in 4..6) vResize[row * vw + x] = 0xFF000000.toInt()
        }
        // Bottom arrowhead (rows 16..20)
        for (row in 0..4) {
            val y = 20 - row
            for (x in (5 - row)..(5 + row)) vResize[y * vw + x] = 0xFF000000.toInt()
        }
        assertEquals(RemoteCursorKind.OTHER, classifyRemoteCursor(vResize, vw, vh, hotspotX = 5, hotspotY = 10))

        // 3. Horizontal resize cursor ↔ (wide & short)
        val hw = 21
        val hh = 11
        val hResize = IntArray(hw * hh) { 0xFF000000.toInt() }
        assertEquals(RemoteCursorKind.OTHER, classifyRemoteCursor(hResize, hw, hh, hotspotX = 10, hotspotY = 5))
    }

    @Test
    fun decodesRichCursorEncodingIn32BitMode() {
        val serverToClient = PipedOutputStream()
        val clientIn = PipedInputStream(serverToClient, 64 * 1024)
        val clientOut = ByteArrayOutputStream()

        // Build a minimal RFB 3.8 server stream: None auth -> ServerInit -> FramebufferUpdate with RichCursor (-239)
        val out = DataOutputStream(serverToClient)
        out.write("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
        out.writeByte(1) // 1 security type
        out.writeByte(1) // None
        out.writeInt(0)  // SecurityResult OK
        // ServerInit: 16x16 desktop
        out.writeShort(16)
        out.writeShort(16)
        out.write(ByteArray(16)) // pixel format
        out.writeInt(3)
        out.write("Mac".toByteArray(Charsets.US_ASCII))

        // FramebufferUpdate with 1 RichCursor rect: 9x19 I-beam with hotspot (4, 9)
        out.writeByte(0) // message type FramebufferUpdate
        out.writeByte(0) // padding
        out.writeShort(1) // 1 rect
        val cw = 9
        val ch = 19
        out.writeShort(4) // hotspotX
        out.writeShort(9) // hotspotY
        out.writeShort(cw)
        out.writeShort(ch)
        out.writeInt(-239) // RichCursor pseudo-encoding

        val pixelsBuf = ByteBuffer.allocate(cw * ch * 4).order(ByteOrder.LITTLE_ENDIAN)
        val maskRowBytes = (cw + 7) / 8
        val mask = ByteArray(maskRowBytes * ch)
        for (y in 0 until ch) {
            for (x in 0 until cw) {
                val opaque = (y in listOf(0, 1, 17, 18)) || (x in 3..5)
                pixelsBuf.putInt(if (opaque) 0x00112233 else 0x00000000)
                if (opaque) {
                    mask[y * maskRowBytes + (x ushr 3)] =
                        (mask[y * maskRowBytes + (x ushr 3)].toInt() or (1 shl (7 - (x and 7)))).toByte()
                }
            }
        }
        out.write(pixelsBuf.array())
        out.write(mask)
        out.flush()
        out.close()

        var receivedCursor: RemoteCursor? = null
        val client = RfbClient(
            rawInput = clientIn,
            rawOutput = clientOut,
            credentials = Credentials(authMode = AuthMode.NONE, allowNone = true),
            callbacks = object : RfbCallbacks {
                override fun onCursor(cursor: RemoteCursor) {
                    receivedCursor = cursor
                }
            },
            options = RfbOptions(appleVirtualDisplay = false),
        )
        client.connect()
        try {
            client.loop()
        } catch (_: java.io.EOFException) {
            // Expected end of test stream
        }
        val cursor = receivedCursor
        assertNotNull("Expected RichCursor callback", cursor)
        assertEquals(cw, cursor!!.width)
        assertEquals(ch, cursor.height)
        assertEquals(4, cursor.hotspotX)
        assertEquals(9, cursor.hotspotY)
        assertEquals(RemoteCursorKind.IBEAM, cursor.kind)
        // Verify transparent pixel has alpha 0 and opaque pixel has alpha 0xFF
        assertEquals(0, cursor.argb[5 * cw + 0])
        assertEquals(0xFF112233.toInt(), cursor.argb[5 * cw + 4])
    }

    @Test
    fun throwsVirtualDisplayUnsupportedOnNonAppleServer() {
        val stream = ByteArrayInputStream("RFB 003.008\n".toByteArray(Charsets.US_ASCII))
        val client = RfbClient(
            rawInput = stream,
            rawOutput = ByteArrayOutputStream(),
            credentials = Credentials(username = "alice", password = "secret", authMode = AuthMode.AUTO),
            callbacks = object : RfbCallbacks {},
            options = RfbOptions(appleVirtualDisplay = true),
        )
        var caught: Throwable? = null
        try {
            client.connect()
        } catch (t: Throwable) {
            caught = t
        }
        assertTrue("Expected VirtualDisplayUnsupportedException, got $caught", caught is VirtualDisplayUnsupportedException)
    }
}
