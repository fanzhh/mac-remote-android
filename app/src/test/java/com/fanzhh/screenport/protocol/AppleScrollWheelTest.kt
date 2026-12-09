package com.fanzhh.screenport.protocol

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream

class AppleScrollWheelTest {
    @Test
    fun appleScrollWheelEncodesExact58ByteEvent2Kind11Frame() {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { out ->
            out.writeAppleScrollWheel(deltaXPoints = 0, deltaYPoints = -36, x = 400, y = 600, continuous = true)
        }
        val bytes = baos.toByteArray()
        assertEquals(58, bytes.size)

        val inp = DataInputStream(ByteArrayInputStream(bytes))
        assertEquals(0x17, inp.readUnsignedByte())
        assertEquals(0x00, inp.readUnsignedByte())
        assertEquals(54, inp.readUnsignedShort())
        assertEquals(1, inp.readUnsignedShort()) // version
        assertEquals(11, inp.readUnsignedShort()) // kind = scrollWheel
        // i16 line deltas (x, y, z)
        assertEquals(0, inp.readShort().toInt())
        assertEquals(-3, inp.readShort().toInt())
        assertEquals(0, inp.readShort().toInt())
        // i32 16.16 fixed-point line deltas (x, y, z)
        assertEquals(0, inp.readInt())
        assertEquals((-36L * 65536L / 10L).toInt(), inp.readInt())
        assertEquals(0, inp.readInt())
        // i32 point deltas (x, y, z)
        assertEquals(0, inp.readInt())
        assertEquals(-36, inp.readInt())
        assertEquals(0, inp.readInt())
        // phases, scrollCount, flags
        assertEquals(0, inp.readInt())
        assertEquals(0, inp.readInt())
        assertEquals(0, inp.readInt())
        assertEquals(2, inp.readInt()) // continuous flag
        // pointer coordinates
        assertEquals(400, inp.readUnsignedShort())
        assertEquals(600, inp.readUnsignedShort())
    }
}
