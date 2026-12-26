package com.perfmon.monitor.data

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

data class AxisScale(
    val maximum: Float,
    val step: Float,
    val ticks: List<Float>,
)

/**
 * Produces a readable auto-scaling axis with nice 1/2/2.5/5 steps. The axis
 * always has at least [intervals] divisions and leaves ~8% headroom so a live
 * line nearing its maximum does not sit on the top border.
 */
fun calculateAxisScale(
    maxValue: Float,
    intervals: Int = 4,
    floor: Float = 0f,
): AxisScale {
    val divisions = intervals.coerceAtLeast(1)
    var rawMax = maxOf(maxValue.coerceAtLeast(0f), floor.coerceAtLeast(0f))
    if (!rawMax.isFinite() || rawMax <= 0f) rawMax = 1f

    val roughStep = rawMax / divisions
    val exponent = floor(log10(roughStep.toDouble())).toInt()
    val magnitude = 10.0.pow(exponent)
    val normalized = roughStep / magnitude
    val niceFraction = when {
        normalized <= 1.0 -> 1.0
        normalized <= 2.0 -> 2.0
        normalized <= 2.5 -> 2.5
        normalized <= 5.0 -> 5.0
        else -> 10.0
    }
    val step = niceFraction * magnitude
    val tickCount = ceil(rawMax * 1.08 / step).toInt().coerceAtLeast(divisions)
    val ticks = (0..tickCount).map { (it * step).toFloat() }
    return AxisScale(
        maximum = (step * tickCount).toFloat(),
        step = step.toFloat(),
        ticks = ticks,
    )
}

val PercentAxisTicks: List<Float> = listOf(0f, 25f, 50f, 75f, 100f)

/**
 * Auto-scaling for byte rates. Steps are multiples of 1024 so labels rendered
 * with binary units (16 KB/s, 32 KB/s, 64 KB/s…) stay round instead of showing
 * values such as 19.5 KB/s that come from decimal-nice steps.
 */
fun calculateBinaryAxisScale(
    maxValue: Float,
    intervals: Int = 4,
    floor: Float = 0f,
): AxisScale {
    val divisions = intervals.coerceAtLeast(1)
    var rawMax = maxOf(maxValue.coerceAtLeast(0f), floor.coerceAtLeast(0f))
    if (!rawMax.isFinite() || rawMax <= 0f) rawMax = 1f

    val roughStep = rawMax / divisions
    val exponent = floor(kotlin.math.ln(roughStep.toDouble()) / kotlin.math.ln(1024.0)).toInt()
    val magnitude = 1024.0.pow(exponent)
    val normalized = roughStep / magnitude
    val niceMultiplier = listOf(1.0, 2.0, 4.0, 8.0, 16.0, 32.0, 64.0, 128.0, 256.0, 512.0)
        .firstOrNull { normalized <= it + 0.0001 } ?: 1024.0
    val step = niceMultiplier * magnitude
    val tickCount = ceil(rawMax * 1.08 / step).toInt().coerceAtLeast(divisions)
    val ticks = (0..tickCount).map { (it * step).toFloat() }
    return AxisScale(
        maximum = (step * tickCount).toFloat(),
        step = step.toFloat(),
        ticks = ticks,
    )
}
