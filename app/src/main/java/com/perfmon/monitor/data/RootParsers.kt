package com.perfmon.monitor.data

import java.util.Locale
import kotlin.math.abs

data class DiskIoTotals(
    val readBytes: Long,
    val writeBytes: Long,
)

/**
 * Sums whole-disk counters from /proc/diskstats. Partitions, loop devices,
 * zram and device-mapper aliases are skipped so the same I/O is not counted
 * twice. The kernel reports sectors in fixed 512-byte units.
 */
object DiskStatsParser {
    private val physicalDisk = Regex(
        "^(mmcblk\\d+|sd[a-z]+|nvme\\d+n\\d+|vd[a-z]+|xvd[a-z]+|ublk\\d+)\$",
    )

    fun parse(text: String): DiskIoTotals? {
        var readBytes = 0L
        var writeBytes = 0L
        var matched = false
        for (rawLine in text.lineSequence()) {
            val columns = rawLine.trim().split(Regex("\\s+"))
            if (columns.size < 10) continue
            if (!physicalDisk.matches(columns[2])) continue
            val sectorsRead = columns[5].toLongOrNull() ?: continue
            val sectorsWritten = columns[9].toLongOrNull() ?: continue
            readBytes += (sectorsRead.coerceAtLeast(0L) * 512L)
            writeBytes += (sectorsWritten.coerceAtLeast(0L) * 512L)
            matched = true
        }
        return if (matched) DiskIoTotals(readBytes, writeBytes) else null
    }
}

object ThermalZoneParser {
    /** Parses root output lines shaped as "zoneId|type|millidegrees". */
    fun parse(text: String): List<ThermalZone> {
        val byName = linkedMapOf<String, ThermalZone>()
        for (rawLine in text.lineSequence()) {
            val columns = rawLine.trim().split('|', limit = 3)
            if (columns.size < 3) continue
            val rawTemperature = columns[2].trim().toDoubleOrNull() ?: continue
            val celsius = normalizeTemperature(rawTemperature)
            if (!celsius.isFinite() || celsius < -40f || celsius > 200f) continue
            val rawName = columns[1].trim().ifEmpty { "thermal_${columns[0].trim()}" }
            val name = friendlyName(rawName)
            val key = name.lowercase(Locale.US)
            val existing = byName[key]
            if (existing == null || celsius > existing.temperatureC) {
                byName[key] = ThermalZone(name = name, temperatureC = celsius)
            }
        }
        return byName.values.sortedByDescending { it.temperatureC }
    }

    private fun normalizeTemperature(raw: Double): Float =
        if (abs(raw) > 1000.0) (raw / 1000.0).toFloat() else raw.toFloat()

    private fun friendlyName(raw: String): String =
        raw.replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .replaceFirstChar { character ->
                if (character.isLowerCase()) character.titlecase(Locale.getDefault()) else character.toString()
            }
}

data class RawProcessInfo(
    val pid: Int,
    val name: String,
    val rssKb: Long,
    val uid: Int,
    val cpuTicks: Long,
    val startTicks: Long,
)

data class ParsedProcessOutput(
    val totalCpuTicks: Long,
    val processes: List<RawProcessInfo>,
)

/**
 * Parses the tab-separated output of the root process script:
 * `pid<TAB>name<TAB>rssKb<TAB>uid<TAB>/proc/pid/stat`.
 */
object RootProcessParser {
    fun parse(output: String): ParsedProcessOutput? {
        var totalCpuTicks: Long? = null
        val processes = ArrayList<RawProcessInfo>()
        for (rawLine in output.lineSequence()) {
            val line = rawLine.trimEnd('\r')
            if (line.startsWith("#STAT ")) {
                totalCpuTicks = parseTotalCpuTicks(line.removePrefix("#STAT "))
                continue
            }
            val columns = line.split('\t')
            if (columns.size < 5) continue
            val pid = columns[0].toIntOrNull()?.takeIf { it > 0 } ?: continue
            val name = columns[1].trim().ifEmpty { "?" }
            val rssKb = columns[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val uid = columns[3].toIntOrNull() ?: -1
            val stat = columns.subList(4, columns.size).joinToString("\t")
            val ticks = parseProcessStat(stat) ?: continue
            processes.add(
                RawProcessInfo(
                    pid = pid,
                    name = name,
                    rssKb = rssKb,
                    uid = uid,
                    cpuTicks = ticks.first,
                    startTicks = ticks.second,
                ),
            )
        }
        if (processes.isEmpty()) return null
        return ParsedProcessOutput(
            totalCpuTicks = totalCpuTicks ?: 0L,
            processes = processes,
        )
    }

    /** Returns (utime + stime, starttime) from a /proc/pid/stat line. */
    private fun parseProcessStat(stat: String): Pair<Long, Long>? {
        val closeParen = stat.lastIndexOf(')')
        if (closeParen < 0) return null
        val fields = stat.substring(closeParen + 1).trim().split(Regex("\\s+"))
        if (fields.size < 20) return null
        val userTicks = fields[11].toLongOrNull() ?: return null
        val systemTicks = fields[12].toLongOrNull() ?: return null
        val startTicks = fields[19].toLongOrNull() ?: return null
        return (userTicks + systemTicks) to startTicks
    }

    private fun parseTotalCpuTicks(cpuLine: String): Long? {
        val columns = cpuLine.trim().split(Regex("\\s+"))
        if (columns.isEmpty() || columns[0] != "cpu") return null
        val values = columns.drop(1).take(8).map { it.toLongOrNull() ?: return null }
        if (values.size < 4) return null
        return values.sum()
    }
}

/**
 * Converts absolute per-process CPU counters into a share of total CPU
 * capacity using deltas between two root process snapshots.
 */
class ProcessCpuTracker {
    private data class Previous(val ticks: Long, val startTicks: Long)

    private var previousTotalTicks = 0L
    private var previousByPid: Map<Int, Previous> = emptyMap()

    fun calculate(output: ParsedProcessOutput): List<ProcessSample> {
        val totalDelta = output.totalCpuTicks - previousTotalTicks
        val samples = output.processes.map { process ->
            val previous = previousByPid[process.pid]?.takeIf { it.startTicks == process.startTicks }
            val cpuPercent = if (
                previous != null &&
                totalDelta > 0L &&
                process.cpuTicks >= previous.ticks
            ) {
                ((process.cpuTicks - previous.ticks).toDouble() / totalDelta * 100.0)
                    .toFloat()
                    .coerceIn(0f, 100f)
            } else {
                null
            }
            ProcessSample(
                pid = process.pid,
                name = process.name,
                uid = process.uid,
                rssBytes = process.rssKb * 1024L,
                cpuPercent = cpuPercent,
            )
        }
        previousTotalTicks = output.totalCpuTicks
        previousByPid = output.processes.associate {
            it.pid to Previous(ticks = it.cpuTicks, startTicks = it.startTicks)
        }
        return samples
    }

    fun reset() {
        previousTotalTicks = 0L
        previousByPid = emptyMap()
    }
}
