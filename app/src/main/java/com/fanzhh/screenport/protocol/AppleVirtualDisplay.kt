package com.fanzhh.screenport.protocol

import java.io.DataOutputStream

internal const val APPLE_DISPLAY_LAYOUT = 0x451
internal const val APPLE_DISPLAY_INFO = 0x44d
internal const val APPLE_DISPLAY_CONFIGURATION = 0x1d

/** Apple RFB 003.889 wire format documented by the remotex project. */
internal fun DataOutputStream.writeAppleDisplayConfiguration(
    width: Int,
    height: Int,
    dynamic: Boolean,
    minimumMaximumHeight: Int = 2160,
    hiDpi: Boolean = false,
) {
    val logicalWidth = if (!dynamic || hiDpi) (width / 2).coerceAtLeast(1) else width
    val logicalHeight = if (!dynamic || hiDpi) (height / 2).coerceAtLeast(1) else height
    val modes = listOf(
        intArrayOf(width, height, logicalWidth, logicalHeight),
        intArrayOf(2880, 1800, 1440, 900),
        intArrayOf(3840, 2160, 1920, 1080),
        intArrayOf(2880, 1620, 1440, 810),
        intArrayOf(2624, 1696, 1312, 848),
    )
    val descriptorLength = 156 + modes.size * 28
    val maximumWidth = maxOf(3840, width)
    val maximumHeight = maxOf(minimumMaximumHeight, height, 2160)
    writeByte(APPLE_DISPLAY_CONFIGURATION)
    writeByte(0)
    writeShort(8 + descriptorLength)
    writeShort(1)
    writeShort(1)
    writeInt(0)
    writeShort(descriptorLength)
    write("GlassPort Virtual Display".toByteArray(Charsets.US_ASCII).copyOf(120))
    writeInt(if (dynamic) 1 else 0)
    writeInt(0)
    writeFloat(maximumWidth * (25.4f / 264))
    writeFloat(maximumHeight * (25.4f / 264))
    writeInt(maximumWidth)
    writeInt(maximumHeight)
    writeShort(0)
    writeShort(0)
    writeInt(7)
    writeShort(modes.size)
    modes.forEach { mode ->
        mode.forEach(::writeInt)
        writeDouble(30.0)
        writeInt(0)
    }
}

internal fun DataOutputStream.writeAppleUpdateArming(width: Int, height: Int) {
    writeByte(9)
    writeByte(0)
    writeShort(1)
    writeInt(0)
    writeShort(0)
    writeShort(0)
    writeShort(width)
    writeShort(height)
}
