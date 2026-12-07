package com.fanzhh.screenport.ui

import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

internal data class VirtualResolution(val label: String, val size: IntSize)

internal fun virtualResolutions(window: IntSize): List<VirtualResolution> {
    if (window.width <= 0 || window.height <= 0) return emptyList()
    val minimum = maxOf(800.0 / window.width, 600.0 / window.height)
    val maximum = minOf(3840.0 / window.width, 3840.0 / window.height)
    if (minimum > maximum) return emptyList()

    fun size(scale: Double) = IntSize(
        (window.width * scale).roundToInt(),
        (window.height * scale).roundToInt(),
    )

    val baselineScale = 1.0.coerceIn(minimum, maximum)
    val baseline = size(baselineScale)
    return listOf("100%" to 1.0, "75%" to 0.75, "50%" to 0.5, "33.3%" to 1.0 / 3)
        .map { (label, fraction) ->
            val target = size((baselineScale * fraction).coerceAtLeast(minimum))
            VirtualResolution(label, IntSize(
                maxOf(target.width, (baseline.width + 2) / 3),
                maxOf(target.height, (baseline.height + 2) / 3),
            ))
        }
}
