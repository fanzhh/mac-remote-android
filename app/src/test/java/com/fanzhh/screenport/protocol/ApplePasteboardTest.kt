package com.fanzhh.screenport.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.util.zip.InflaterInputStream

class ApplePasteboardTest {
    @Test
    fun writesChineseAndEmojiAsAnAppleUtf8PasteboardFlavor() {
        val text = "中文🙂"
        val packet = DataInputStream(ByteArrayInputStream(applePasteboardMessage(text)))
        assertEquals(0x1f000000, packet.readInt())
        assertEquals(0, packet.readInt())
        val archiveSize = packet.readInt()
        val compressedSize = packet.readInt()
        assertEquals(packet.available(), compressedSize)
        val archive = InflaterInputStream(packet).use { it.readBytes() }
        assertEquals(archiveSize, archive.size)
        DataInputStream(ByteArrayInputStream(archive)).use { data ->
            assertEquals(1, data.readInt())
            val flavor = ByteArray(data.readInt()).also(data::readFully)
            assertEquals("public.utf8-plain-text", flavor.toString(Charsets.US_ASCII))
            assertEquals(0, data.readInt())
            assertEquals(0, data.readInt())
            val payload = ByteArray(data.readInt()).also(data::readFully)
            assertEquals(text, payload.toString(Charsets.UTF_8))
            assertEquals(0, data.available())
        }
    }

    @Test
    fun parsesUtf8TextBackFromApplePasteboardArchive() {
        val text = "来自 Mac 的中文剪贴板\n第二行 ✨"
        val packet = applePasteboardMessage(text)
        val compressed = packet.copyOfRange(16, packet.size)
        assertEquals(text, parseApplePasteboardArchive(compressed))
    }
}
