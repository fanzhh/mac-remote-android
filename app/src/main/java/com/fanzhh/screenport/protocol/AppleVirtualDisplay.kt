package com.fanzhh.screenport.protocol

import java.io.DataOutputStream

internal const val APPLE_DISPLAY_LAYOUT = 0x451
internal const val APPLE_DISPLAY_INFO = 0x44d
internal const val APPLE_DISPLAY_CONFIGURATION = 0x1d
internal const val APPLE_EVENT2 = 0x17
internal const val APPLE_EVENT2_SCROLL_WHEEL = 11
internal const val APPLE_SCROLL_FLAG_CONTINUOUS = 1 shl 1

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

/**
 * Writes an Apple RFB 003.889 scroll-wheel message (`0x17` event2, kind 11, 58 bytes).
 *
 * `deltaYPoints` follows macOS CGEvent sign: positive scrolls UP, negative scrolls DOWN.
 * Standard VNC PointerEvent wheel bits (8/16) are ignored by macOS in RFB 003.889 mode,
 * so virtual-display sessions must use this message for vertical/horizontal scrolling.
 */
internal fun DataOutputStream.writeAppleScrollWheel(
    deltaXPoints: Int,
    deltaYPoints: Int,
    x: Int,
    y: Int,
    continuous: Boolean = true,
) {
    val pointsPerLine = 10
    val axes = intArrayOf(deltaXPoints, deltaYPoints, 0)
    writeByte(APPLE_EVENT2)
    writeByte(0)
    writeShort(54) // body length
    writeShort(1) // version
    writeShort(APPLE_EVENT2_SCROLL_WHEEL)
    for (points in axes) {
        val lines = (points / pointsPerLine).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
        writeShort(lines)
    }
    for (points in axes) {
        val fixed = (points.toLong() * 65536L / pointsPerLine.toLong())
            .coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())
            .toInt()
        writeInt(fixed)
    }
    for (points in axes) {
        writeInt(points)
    }
    writeInt(0) // scroll phase (none)
    writeInt(0) // momentum phase (none)
    writeInt(0) // scroll count
    writeInt(if (continuous) APPLE_SCROLL_FLAG_CONTINUOUS else 0)
    writeShort(x and 0xffff)
    writeShort(y and 0xffff)
}
