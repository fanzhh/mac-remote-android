package com.fanzhh.screenport.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.ByteArrayOutputStream

class VncDesTest {
    @Test
    fun knownChallengeResponse() {
        val challenge = hex("612522e570df96c66abf7a915c9c8f12")
        val response = VncDes.encrypt(challenge, "12345678")
        assertArrayEquals(hex("cefa1c1e1db496346b281bc59ca6025f"), response)
    }

    @Test
    fun padsAndReversesPasswordBits() {
        val challenge = ByteArray(16) { it.toByte() }
        assertArrayEquals(
            hex("b866924125c8eebb9debc1db61c538e2"),
            VncDes.encrypt(challenge, "password"),
        )
        assertEquals(0x8c, VncDes.reverseBits('1'.code))
    }

    private fun hex(text: String): ByteArray =
        ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
}

class ZrleDecoderTest {
    @Test
    fun solidTile() {
        val fb = IntArray(8 * 2)
        val data = ByteArrayOutputStream().apply {
            write(1)
            cpixel(0x112233, this)
        }.toByteArray()
        ZrleDecoder(data).decodeInto(fb, 8, 0, 0, 8, 2)
        fb.forEach { assertEquals(0xFF112233.toInt(), it) }
    }

    @Test
    fun rawTile() {
        val fb = IntArray(3 * 2)
        val out = ByteArrayOutputStream()
        out.write(0)
        var index = 0
        repeat(6) {
            cpixel(0x010101 * index, out)
            index++
        }
        ZrleDecoder(out.toByteArray()).decodeInto(fb, 3, 0, 0, 3, 2)
        assertEquals(0xFF000000.toInt(), fb[0])
        assertEquals(0xFF050505.toInt(), fb[5])
    }

    @Test
    fun packedPaletteRowPadding() {
        val width = 5
        val height = 2
        val fb = IntArray(width * height)
        val out = ByteArrayOutputStream()
        out.write(2) // two colours, one bit per pixel
        cpixel(0xAA0000, out)
        cpixel(0x00BB00, out)
        // rows: B A B A B -> 01010 000 = 0x50 ; A B A B A -> 10101 000 = 0xA8
        out.write(0x50)
        out.write(0xA8)
        ZrleDecoder(out.toByteArray()).decodeInto(fb, width, 0, 0, width, height)
        val palette = intArrayOf(0xFFAA0000.toInt(), 0xFF00BB00.toInt())
        for (y in 0 until height) {
            for (x in 0 until width) {
                val expected = if ((x + y) % 2 == 0) palette[0] else palette[1]
                assertEquals("pixel $x,$y", expected, fb[y * width + x])
            }
        }
    }

    @Test
    fun plainRle() {
        val fb = IntArray(4 * 4)
        val out = ByteArrayOutputStream()
        out.write(128)
        cpixel(0x224466, out)
        out.write(15) // run length 16
        ZrleDecoder(out.toByteArray()).decodeInto(fb, 4, 0, 0, 4, 4)
        fb.forEach { assertEquals(0xFF224466.toInt(), it) }
    }

    @Test
    fun paletteRle() {
        val width = 8
        val height = 2
        val fb = IntArray(width * height)
        val out = ByteArrayOutputStream()
        out.write(131) // palette of 3
        cpixel(0x111111, out)
        cpixel(0x222222, out)
        cpixel(0x333333, out)
        out.write(0x00) // 1 px of colour 0
        out.write(0x81) // colour 1 + run
        out.write(3) // 4 px
        out.write(0x82) // colour 2 + run
        out.write(10) // 11 px
        ZrleDecoder(out.toByteArray()).decodeInto(fb, width, 0, 0, width, height)
        assertEquals(0xFF111111.toInt(), fb[0])
        for (i in 1..4) assertEquals(0xFF222222.toInt(), fb[i])
        for (i in 5 until 16) assertEquals(0xFF333333.toInt(), fb[i])
    }

    private fun cpixel(rgb: Int, out: ByteArrayOutputStream) {
        out.write(rgb and 0xFF)
        out.write((rgb shr 8) and 0xFF)
        out.write((rgb shr 16) and 0xFF)
    }
}
