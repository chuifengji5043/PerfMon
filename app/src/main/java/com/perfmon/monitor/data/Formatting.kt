package com.perfmon.monitor.data

import java.util.Locale
import kotlin.math.abs

data class MetricParts(
    val value: String,
    val unit: String,
)

private val byteUnits = listOf("B", "KB", "MB", "GB", "TB")

private fun fixed(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals.coerceIn(0, 3)}f", value)

/**
 * Splits a byte value into a display value and unit so the UI can style the unit
 * separately from the large metric.
 */
fun bytesParts(bytes: Double, forRate: Boolean = false): MetricParts {
    val negative = bytes < 0
    var value = abs(bytes)
    var unitIndex = 0
    if (value >= 1024.0) {
        while (value >= 1024.0 && unitIndex < byteUnits.lastIndex) {
            value /= 1024.0
            unitIndex++
        }
    } else {
        return MetricParts(
            value = (if (negative) "-" else "") + fixed(value, 0),
            unit = byteUnits[0] + if (forRate) "/s" else "",
        )
    }
    val decimals = when {
        value < 10 -> 2
        value < 100 -> 1
        else -> 0
    }
    val unit = byteUnits[unitIndex] + if (forRate) "/s" else ""
    return MetricParts(
        value = (if (negative) "-" else "") + fixed(value, decimals),
        unit = unit,
    )
}

fun formatBytes(bytes: Long): String =
    bytesParts(bytes.toDouble()).let { "${it.value} ${it.unit}" }

fun formatRate(bytesPerSec: Double): String =
    bytesParts(bytesPerSec, forRate = true).let { "${it.value} ${it.unit}" }

/** Compact axis labels: 25%, 750 KB/s, 1.5 MB/s, 2 GB/s. */
fun formatAxisRate(bytesPerSec: Float): String {
    val parts = bytesParts(bytesPerSec.toDouble(), forRate = true)
    val trimmed = if (parts.value.contains('.')) {
        parts.value.trimEnd('0').trimEnd('.')
    } else {
        parts.value
    }
    return "$trimmed ${parts.unit}"
}

fun formatPercent(value: Float, decimals: Int = 0): String =
    "${fixed(value.toDouble(), decimals)}%"

fun formatGhz(khz: Int?): String {
    if (khz == null || khz <= 0) return "—"
    return if (khz >= 1_000_000) {
        "${fixed(khz / 1_000_000.0, 2)} GHz"
    } else {
        "${fixed(khz / 1000.0, 0)} MHz"
    }
}

fun formatGhzCompact(khz: Int?): String {
    if (khz == null || khz <= 0) return "—"
    return if (khz >= 1_000_000) {
        "${fixed(khz / 1_000_000.0, 2)}G"
    } else {
        "${fixed(khz / 1000.0, 0)}M"
    }
}

fun formatTemperature(celsius: Float?): String =
    if (celsius == null) "—" else "${fixed(celsius.toDouble(), 1)} °C"

fun formatTemperatureCompact(celsius: Float?): String =
    if (celsius == null) "—" else "${fixed(celsius.toDouble(), 1)}°C"

fun formatPower(watts: Float?): String =
    if (watts == null) "—" else "${fixed(watts.toDouble(), 1)} W"

fun formatVoltage(millivolts: Int?): String =
    if (millivolts == null) "—" else "${fixed(millivolts / 1000.0, 2)} V"

fun formatChargeCounter(microampHours: Int?): String =
    if (microampHours == null || microampHours <= 0) {
        "—"
    } else {
        "${fixed(microampHours / 1000.0, 0)} mAh"
    }

fun formatPlainNumber(value: Float, decimals: Int = 2): String =
    fixed(value.toDouble(), decimals)

fun formatLinkKbps(kbps: Int?): String {
    if (kbps == null || kbps <= 0) return "—"
    return if (kbps >= 1000) {
        "${fixed(kbps / 1000.0, 1)} Mbps"
    } else {
        "$kbps Kbps"
    }
}

/** Uptime in the compact form used by Windows Task Manager: 2天 03:12:45. */
fun formatUptime(milliseconds: Long, english: Boolean = false): String {
    val totalSeconds = (milliseconds.coerceAtLeast(0) / 1000)
    val days = totalSeconds / 86_400
    val hours = (totalSeconds % 86_400) / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    val clock = String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    return if (days > 0) {
        if (english) "${days}d $clock" else "${days}天 $clock"
    } else {
        clock
    }
}

/** Short uptime for tight overview strips: 2天3时 / 4时12分 / 12分. */
fun formatUptimeCompact(milliseconds: Long, english: Boolean = false): String {
    val totalMinutes = milliseconds.coerceAtLeast(0) / 60_000
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> if (english) "${days}d ${hours}h" else "${days}天${hours}时"
        hours > 0 -> if (english) "${hours}h ${minutes}m" else "${hours}时${minutes}分"
        else -> if (english) "${minutes}m" else "${minutes}分"
    }
}

fun formatCount(count: Long): String =
    String.format(Locale.US, "%,d", count)

fun formatClockTime(timestampMs: Long): String =
    java.text.SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(java.util.Date(timestampMs))

fun formatPercentCompact(value: Float): String = fixed(value.toDouble(), 1) + "%"

fun formatStorageUse(sample: StorageSample): String =
    "${formatBytes(sample.usedBytes)} / ${formatBytes(sample.totalBytes)}"

fun formatLevel(levelPercent: Int): String =
    if (levelPercent in 0..100) "$levelPercent%" else "—"

fun formatTemperatureDegreesOnly(celsius: Float?): String =
    if (celsius == null) "—" else "${fixed(celsius.toDouble(), 1)}°"
