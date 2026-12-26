package com.perfmon.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattingTest {
    @Test
    fun bytesAndRatesUseBinaryUnitsWithReadablePrecision() {
        assertEquals(MetricParts("0", "B"), bytesParts(0.0))
        assertEquals(MetricParts("0", "B/s"), bytesParts(0.0, forRate = true))
        assertEquals("0 B/s", formatRate(0.0))
        assertEquals(MetricParts("1.00", "KB"), bytesParts(1024.0))
        assertEquals(MetricParts("1.50", "KB/s"), bytesParts(1536.0, forRate = true))
        assertEquals(MetricParts("6.82", "GB"), bytesParts(6.82 * 1024 * 1024 * 1024))
        assertEquals(MetricParts("1.25", "MB/s"), bytesParts(1.25 * 1024 * 1024, forRate = true))
        assertEquals("1.00 KB", formatBytes(1024))
        assertEquals("2.00 MB/s", formatRate(2.0 * 1024 * 1024))
        assertEquals("2 MB/s", formatAxisRate(2.0f * 1024 * 1024))
        assertEquals("16 KB/s", formatAxisRate(16f * 1024f))
    }

    @Test
    fun frequencyPowerVoltageAndTemperatureFormatting() {
        assertEquals("2.40 GHz", formatGhz(2_400_000))
        assertEquals("2.40G", formatGhzCompact(2_400_000))
        assertEquals("800 MHz", formatGhz(800_000))
        assertEquals("—", formatGhz(null))
        assertEquals("—", formatGhz(0))
        assertEquals("3.4 W", formatPower(3.42f))
        assertEquals("—", formatPower(null))
        assertEquals("4.21 V", formatVoltage(4210))
        assertEquals("3500 mAh", formatChargeCounter(3_500_000))
        assertEquals("—", formatChargeCounter(-1))
        assertEquals("31.5 °C", formatTemperature(31.5f))
        assertEquals("—", formatTemperature(null))
    }

    @Test
    fun uptimeUsesTaskManagerLikeClock() {
        assertEquals("00:00:00", formatUptime(0))
        assertEquals("01:01:01", formatUptime(3_661_000))
        assertEquals("1天 01:01:01", formatUptime(90_061_000))
        assertEquals("1天1时", formatUptimeCompact(90_061_000))
        assertEquals("4时12分", formatUptimeCompact(15_120_000))
        assertEquals("12分", formatUptimeCompact(720_000))
    }

    @Test
    fun linkAndPercentFormatting() {
        assertEquals("—", formatLinkKbps(null))
        assertEquals("500 Kbps", formatLinkKbps(500))
        assertEquals("1.5 Mbps", formatLinkKbps(1500))
        assertEquals("42%", formatPercent(42.4f))
        assertEquals("42.4%", formatPercent(42.4f, 1))
        assertTrue(formatPlainNumber(1.234f).startsWith("1.23"))
    }
}
