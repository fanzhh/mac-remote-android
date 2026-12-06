package com.fanzhh.screenport.net

import java.io.IOException
import kotlin.math.abs
import kotlin.math.ln

private data class MacDisplayMode(
    val number: Int,
    val width: Int,
    val height: Int,
    val current: Boolean,
)

private val displayIdPattern = Regex(
    """(?m)^Persistent screen id: ([0-9a-fA-F-]{36})\r?$""",
)
private val displayModePattern = Regex("""(?m)^ +mode (\d+): res:(\d+)x(\d+)([^\r\n]*)""")

/** Returns a displayplacer argument for a single display, or null if its current mode fits best. */
internal fun selectMacDisplayMode(listing: String, targetWidth: Int, targetHeight: Int): String? {
    require(targetWidth > 0 && targetHeight > 0)
    val displayId = displayIdPattern.findAll(listing).singleOrNull()?.groupValues?.get(1)
        ?: throw IOException("自动适配需要 Mac 当前只有一个显示器")
    val rotation = Regex("""(?m)^Rotation: (0|90|180|270)\b""")
        .find(listing)?.groupValues?.get(1)
        ?: throw IOException("无法识别 Mac 当前的显示器方向")
    val modes = displayModePattern.findAll(listing).map { match ->
        val (_, number, width, height, details) = match.groupValues
        MacDisplayMode(number.toInt(), width.toInt(), height.toInt(), "<-- current mode" in details)
    }.filter { it.width > 0 && it.height > 0 }.toList()
    val current = modes.singleOrNull { it.current }
        ?: throw IOException("无法识别 Mac 当前的显示模式")
    val targetAspect = targetWidth.toDouble() / targetHeight
    val targetArea = targetWidth.toDouble() * targetHeight
    val best = modes.minWith(compareBy<MacDisplayMode> {
        val aspectError = abs(ln((it.width.toDouble() / it.height) / targetAspect))
        val areaError = abs(ln((it.width.toDouble() * it.height) / targetArea))
        aspectError + 0.22 * areaError
    }.thenBy { it != current })
    if (best.width == current.width && best.height == current.height) return null
    return "\"id:$displayId mode:${best.number} origin:(0,0) degree:$rotation\""
}
