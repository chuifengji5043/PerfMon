package com.perfmon.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMathTest {
    @Test
    fun zeroAndInvalidInputsStillProduceUsableAxis() {
        val zero = calculateAxisScale(0f)
        assertEquals(0f, zero.ticks.first())
        assertTrue(zero.ticks.size >= 5)
        assertTrue(zero.maximum > 0f)
        val invalid = calculateAxisScale(Float.NaN)
        assertTrue(invalid.maximum.isFinite())
        assertEquals(invalid.maximum, invalid.ticks.last())
    }

    @Test
    fun axisAlwaysCoversDataWithHeadroomAndNiceSteps() {
        listOf(1f, 37f, 100f, 1_536_000f, 12_345_678f).forEach { input ->
            val axis = calculateAxisScale(input, intervals = 4, floor = 64f * 1024f)
            assertTrue("axis ${axis.maximum} must cover $input", axis.maximum >= input * 1.08f - 0.01f)
            assertTrue(axis.step > 0f)
            assertTrue(axis.ticks.size >= 5)
            assertEquals(0f, axis.ticks.first(), 0.0001f)
            assertEquals(axis.maximum, axis.ticks.last(), axis.maximum * 0.0001f)
            axis.ticks.zipWithNext().forEach { (a, b) ->
                assertEquals(axis.step, b - a, axis.step * 0.001f)
            }
            // Nice numbers: the leading significant digit is 1, 2, 2.5 or 5.
            var normalized = axis.step
            while (normalized >= 10f) normalized /= 10f
            while (normalized < 1f) normalized *= 10f
            val leading = normalized
            val isNice = listOf(1f, 2f, 2.5f, 5f).any { kotlin.math.abs(leading - it) < 0.01f }
            assertTrue("step $leading should be a nice number", isNice)
        }
    }

    @Test
    fun networkFloorKeepsEmptyChartReadable() {
        val scale = calculateBinaryAxisScale(0f, intervals = 4, floor = 64f * 1024f)
        assertEquals(80f * 1024f, scale.maximum)
        assertEquals(
            listOf(0f, 16f, 32f, 48f, 64f, 80f).map { it * 1024f },
            scale.ticks,
        )
        assertNotNull(scale.ticks)
    }

    @Test
    fun binaryRateAxisProducesRoundKilobyteOrMegabyteTicks() {
        listOf(20f, 1_536_000f, 12_345_678f).forEach { input ->
            val scale = calculateBinaryAxisScale(input, intervals = 4, floor = 64f * 1024f)
            assertTrue(scale.maximum >= input * 1.08f - 0.01f)
            assertTrue(scale.ticks.size >= 5)
            assertEquals(0f, scale.ticks.first(), 0.0001f)
            assertEquals(scale.maximum, scale.ticks.last(), scale.maximum * 0.0001f)
            // Every tick in bytes must be an exact multiple of 1 KiB so the
            // binary formatter never shows fractions such as 19.5 KB/s.
            scale.ticks.forEach { tick ->
                val kib = tick / 1024f
                assertEquals(kib, kotlin.math.round(kib), 0.001f)
            }
        }
    }
}
