package com.fanzhh.screenport.net

import java.io.IOException
import kotlin.math.abs
import kotlin.math.ln

data class SupportedDisplayMode(
    val width: Int,
    val height: Int,
    val current: Boolean,
)

private data class MacDisplayMode(
    val number: Int,
    val width: Int,
    val height: Int,
    val current: Boolean,
)

private data class ParsedMacDisplay(
    val displayId: String,
    val rotation: String,
    val modes: List<MacDisplayMode>,
    val current: MacDisplayMode,
)

private val displayIdPattern = Regex(
    """(?m)^Persistent screen id: ([0-9a-fA-F-]{36})\r?$""",
)
private val displayModePattern = Regex("""(?m)^ +mode (\d+): res:(\d+)x(\d+)([^\r\n]*)""")

internal data class MacDisplayAdjustment(
    val displayId: String,
    val rotation: String,
    val originalMode: Int,
    val targetMode: Int,
)

private fun parseMacDisplay(listing: String): ParsedMacDisplay {
    val displayId = displayIdPattern.findAll(listing).singleOrNull()?.groupValues?.get(1)
        ?: throw IOException("调整分辨率需要 Mac 当前只有一个显示器")
    val rotation = Regex("""(?m)^Rotation: (0|90|180|270)\b""")
        .find(listing)?.groupValues?.get(1)
        ?: throw IOException("无法识别 Mac 当前的显示器方向")
    val modes = displayModePattern.findAll(listing).map { match ->
        val (_, number, width, height, details) = match.groupValues
        MacDisplayMode(number.toInt(), width.toInt(), height.toInt(), "<-- current mode" in details)
    }.filter { it.width > 0 && it.height > 0 }.toList()
    val current = modes.singleOrNull { it.current }
        ?: throw IOException("无法识别 Mac 当前的显示模式")
    return ParsedMacDisplay(displayId, rotation, modes, current)
}

internal fun listSupportedDisplayModes(listing: String): List<SupportedDisplayMode> {
    val parsed = parseMacDisplay(listing)
    return parsed.modes
        .groupBy { it.width to it.height }
        .map { (size, group) ->
            SupportedDisplayMode(
                width = size.first,
                height = size.second,
                current = group.any { it.current },
            )
        }
        .sortedWith(
            compareByDescending<SupportedDisplayMode> { it.width.toLong() * it.height.toLong() }
                .thenByDescending { it.width },
        )
}

internal fun currentMacDisplaySize(listing: String): Pair<Int, Int> {
    val current = parseMacDisplay(listing).current
    return current.width to current.height
}

/** Returns the initial and target modes, or null if the current mode fits best. */
internal fun selectMacDisplayMode(
    listing: String,
    targetWidth: Int,
    targetHeight: Int,
): MacDisplayAdjustment? {
    require(targetWidth > 0 && targetHeight > 0)
    val parsed = parseMacDisplay(listing)
    val current = parsed.current
    val targetAspect = targetWidth.toDouble() / targetHeight
    val targetArea = targetWidth.toDouble() * targetHeight
    val best = parsed.modes.minWith(compareBy<MacDisplayMode> {
        val aspectError = abs(ln((it.width.toDouble() / it.height) / targetAspect))
        val areaError = abs(ln((it.width.toDouble() * it.height) / targetArea))
        aspectError + 0.22 * areaError
    }.thenBy { it != current })
    if (best.width == current.width && best.height == current.height) return null
    return MacDisplayAdjustment(parsed.displayId, parsed.rotation, current.number, best.number)
}
