package com.fanzhh.screenport.protocol

import java.io.IOException

/** Thrown for protocol-level failures with a message suitable for the UI. */
class RfbException(message: String, cause: Throwable? = null) : IOException(message, cause)

enum class AuthMode { AUTO, MAC_ACCOUNT, VNC_PASSWORD, NONE }

data class Credentials(
    val username: String = "",
    val password: String = "",
    val authMode: AuthMode = AuthMode.AUTO,
    /** Allow unauthenticated servers. Off by default: macOS never needs this. */
    val allowNone: Boolean = false,
)

data class RfbOptions(
    /** ZRLE, CopyRect, Raw and DesktopSize pseudo-encoding. */
    val encodings: IntArray = intArrayOf(16, 1, 0, -223),
    val shared: Boolean = true,
    val maxPixels: Int = 16_000_000,
    val appleVirtualDisplay: Boolean = false,
    val viewOnly: Boolean = false,
)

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
    fun onBell() {}
}
