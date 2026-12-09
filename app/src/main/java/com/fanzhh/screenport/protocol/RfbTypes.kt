package com.fanzhh.screenport.protocol

import java.io.IOException

/** Thrown for protocol-level failures with a message suitable for the UI. */
open class RfbException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** Thrown when the server or selected auth method does not support Apple Virtual Display. */
class VirtualDisplayUnsupportedException(message: String, cause: Throwable? = null) : RfbException(message, cause)

enum class RemoteCursorKind { ARROW, IBEAM, OTHER }

data class RemoteCursor(
    val width: Int,
    val height: Int,
    val hotspotX: Int,
    val hotspotY: Int,
    val argb: IntArray,
    val kind: RemoteCursorKind,
)

enum class AuthMode { AUTO, MAC_ACCOUNT, VNC_PASSWORD, NONE }

/**
 * Negotiable RFB true-colour pixel formats (RFC 6143 §7.4 & §7.7.6).
 * Lower depths reduce ZRLE CPIXEL size and collapse subtle anti-aliasing noise
 * so palette/RLE compression shrinks slow-link frames by 3x–10x.
 */
enum class RfbPixelFormat(
    val bitsPerPixel: Int,
    val depth: Int,
    val redMax: Int,
    val greenMax: Int,
    val blueMax: Int,
    val redShift: Int,
    val greenShift: Int,
    val blueShift: Int,
    val rawBytesPerPixel: Int,
    val cpixelBytes: Int,
) {
    TRUE_COLOR_32(
        bitsPerPixel = 32,
        depth = 24,
        redMax = 255,
        greenMax = 255,
        blueMax = 255,
        redShift = 16,
        greenShift = 8,
        blueShift = 0,
        rawBytesPerPixel = 4,
        cpixelBytes = 3,
    ),
    RGB565_16(
        bitsPerPixel = 16,
        depth = 16,
        redMax = 31,
        greenMax = 63,
        blueMax = 31,
        redShift = 11,
        greenShift = 5,
        blueShift = 0,
        rawBytesPerPixel = 2,
        cpixelBytes = 2,
    ),
    RGB332_8(
        bitsPerPixel = 8,
        depth = 8,
        redMax = 7,
        greenMax = 7,
        blueMax = 3,
        redShift = 5,
        greenShift = 2,
        blueShift = 0,
        rawBytesPerPixel = 1,
        cpixelBytes = 1,
    ),
}

data class Credentials(
    val username: String = "",
    val password: String = "",
    val authMode: AuthMode = AuthMode.AUTO,
    /** Allow unauthenticated servers. Off by default: macOS never needs this. */
    val allowNone: Boolean = false,
)

data class RfbOptions(
    /** ZRLE, CopyRect, Raw, DesktopSize and RichCursor (-239) pseudo-encodings. */
    val encodings: IntArray = intArrayOf(16, 1, 0, -223, -239),
    val shared: Boolean = true,
    val maxPixels: Int = 16_000_000,
    val appleVirtualDisplay: Boolean = false,
    val viewOnly: Boolean = false,
    val initialPixelFormat: RfbPixelFormat = RfbPixelFormat.TRUE_COLOR_32,
    val adaptivePixelFormat: Boolean = false,
) {
    /** Keeps binary/source compatibility with 5-arg Java callers such as E2E harnesses. */
    constructor(
        encodings: IntArray,
        shared: Boolean,
        maxPixels: Int,
        appleVirtualDisplay: Boolean,
        viewOnly: Boolean,
    ) : this(
        encodings = encodings,
        shared = shared,
        maxPixels = maxPixels,
        appleVirtualDisplay = appleVirtualDisplay,
        viewOnly = viewOnly,
        initialPixelFormat = RfbPixelFormat.TRUE_COLOR_32,
        adaptivePixelFormat = false,
    )
}

data class DirtyRect(val x: Int, val y: Int, val width: Int, val height: Int) {
    fun union(other: DirtyRect): DirtyRect {
        val left = minOf(x, other.x)
        val top = minOf(y, other.y)
        val right = maxOf(x + width, other.x + other.width)
        val bottom = maxOf(y + height, other.y + other.height)
        return DirtyRect(left, top, right - left, bottom - top)
    }
}

interface RfbCallbacks {
    fun onConnected(desktopName: String, width: Int, height: Int) {}
    fun onAuthenticated(method: String) {}
    fun onFrame(dirty: DirtyRect?) {}
    fun onResize(width: Int, height: Int) {}
    fun onClipboard(text: String) {}
    fun onCursor(cursor: RemoteCursor) {}
    fun onBell() {}
}
