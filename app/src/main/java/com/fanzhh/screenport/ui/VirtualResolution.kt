package com.fanzhh.screenport.ui

import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class VirtualResolution(
    val label: String,
    val size: IntSize,
    val hiDpi: Boolean = false,
) {
    val logicalSize: IntSize
        get() = if (hiDpi) IntSize(size.width / 2, size.height / 2) else size
}

internal fun virtualResolutions(window: IntSize, hiDpi: Boolean = false): List<VirtualResolution> {
    if (window.width <= 0 || window.height <= 0) return emptyList()
    // macOS virtual displays require at least 800x600 logical points at both 1x and 2x;
    // at 2x Retina HiDPI that corresponds to 1600x1200 backing pixels (capped at 3840x3840).
    val minW = if (hiDpi) 1600.0 else 800.0
    val minH = if (hiDpi) 1200.0 else 600.0
    val maxDim = 3840.0
    val minimum = maxOf(minW / window.width, minH / window.height)
    val maximum = minOf(maxDim / window.width, maxDim / window.height)

    fun align(value: Int): Int = if (hiDpi) (value and 1.inv()).coerceAtLeast(2) else value

    if (minimum > maximum) {
        if (!hiDpi) return emptyList()
        // Ultra-tall portrait phones (aspect ratio > 2.4:1) exceed 3840px height at 1600px width;
        // clamp to the closest 2x HiDPI mode within macOS's 3840px backing ceiling.
        val portrait = window.height >= window.width
        val clamped = if (portrait) {
            IntSize(1600, 3840)
        } else {
            IntSize(3840, 1200)
        }
        return listOf(VirtualResolution("100%", clamped, hiDpi = true))
    }

    fun size(scale: Double) = IntSize(
        align((window.width * scale).roundToInt()).coerceIn(minW.toInt(), maxDim.toInt()),
        align((window.height * scale).roundToInt()).coerceIn(minH.toInt(), maxDim.toInt()),
    )

    val baselineScale = (if (hiDpi) maxOf(1.0, minimum) else 1.0).coerceIn(minimum, maximum)
    val baseline = size(baselineScale)
    return listOf("100%" to 1.0, "75%" to 0.75, "50%" to 0.5, "33.3%" to 1.0 / 3)
        .map { (label, fraction) ->
            val target = size((baselineScale * fraction).coerceAtLeast(minimum))
            VirtualResolution(
                label = label,
                size = IntSize(
                    align(maxOf(target.width, (baseline.width + 2) / 3)).coerceIn(minW.toInt(), maxDim.toInt()),
                    align(maxOf(target.height, (baseline.height + 2) / 3)).coerceIn(minH.toInt(), maxDim.toInt()),
                ),
                hiDpi = hiDpi,
            )
        }
}

/**
 * Returns true when a 2x Retina virtual display request was rejected or clamped
 * by macOS into a mismatched orientation/aspect ratio (e.g. tall portrait phone
 * falling back to a 16:9 or 4:3 landscape desktop), so the client can
 * automatically fall back to 1x to fit the phone screen.
 */
internal fun shouldFallbackFromHiDpi(
    requested: IntSize,
    hiDpi: Boolean,
    actualWidth: Int,
    actualHeight: Int,
): Boolean {
    if (!hiDpi) return false
    if (requested.width <= 0 || requested.height <= 0 || actualWidth <= 0 || actualHeight <= 0) return false
    val requestedPortrait = requested.height > requested.width
    val actualPortrait = actualHeight > actualWidth
    if (requestedPortrait != actualPortrait) return true
    val requestedAspect = requested.width.toFloat() / requested.height.toFloat()
    val actualAspect = actualWidth.toFloat() / actualHeight.toFloat()
    return abs(actualAspect - requestedAspect) / requestedAspect > 0.25f
}
