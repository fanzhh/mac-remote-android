package com.fanzhh.screenport.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer

class AppleVirtualDisplayTest {
    @Test
    fun configurationCarriesPortraitSizeAndDynamicFlag() {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).writeAppleDisplayConfiguration(1080, 2400, dynamic = true)
        val packet = ByteBuffer.wrap(bytes.toByteArray())
        val descriptor = 12
        val firstMode = descriptor + 156

        assertEquals(0x1d, packet.get(0).toInt())
        assertEquals(packet.capacity() - 4, packet.getShort(2).toInt())
        assertEquals(1, packet.getShort(6).toInt())
        assertEquals(1, packet.getInt(descriptor + 122))
        assertEquals(2400, packet.getInt(descriptor + 142))
        assertEquals(1080, packet.getInt(firstMode))
        assertEquals(2400, packet.getInt(firstMode + 4))
    }
}
