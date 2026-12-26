package com.perfmon.monitor.data

data class CpuTimes(
    val total: Long,
    val idle: Long,
)

data class ProcStatSnapshot(
    val total: CpuTimes?,
    val cores: Map<Int, CpuTimes>,
)

object ProcStatParser {
    /** Parses the aggregate cpu line and cpuN lines from Linux /proc/stat. */
    fun parse(text: String): ProcStatSnapshot? {
        var total: CpuTimes? = null
        val cores = linkedMapOf<Int, CpuTimes>()
        for (rawLine in text.lineSequence()) {
            val line = rawLine.trim()
            if (!line.startsWith("cpu")) continue
            val columns = line.split(Regex("\\s+"))
            val label = columns.firstOrNull() ?: continue
            if (label == "cpu") {
                total = parseTimes(columns.drop(1))
            } else if (label.startsWith("cpu")) {
                val index = label.removePrefix("cpu").toIntOrNull() ?: continue
                parseTimes(columns.drop(1))?.let { cores[index] = it }
            }
        }
        return if (total == null && cores.isEmpty()) null else ProcStatSnapshot(total, cores)
    }

    private fun parseTimes(fields: List<String>): CpuTimes? {
        // user nice system idle iowait irq softirq steal; guest fields are
        // already included in user/nice and must not be counted twice.
        val values = fields.take(8).map { it.toLongOrNull() ?: return null }
        if (values.size < 4) return null
        val idle = values[3] + values.getOrElse(4) { 0L }
        return CpuTimes(total = values.sum(), idle = idle)
    }

    /** Returns utilization in percent, or null when there is no usable delta. */
    fun usage(previous: CpuTimes?, current: CpuTimes?): Float? {
        if (previous == null || current == null) return null
        val totalDelta = current.total - previous.total
        val idleDelta = current.idle - previous.idle
        if (totalDelta <= 0L) return null
        return ((totalDelta - idleDelta).toDouble() / totalDelta * 100.0)
            .toFloat()
            .coerceIn(0f, 100f)
    }
}

data class MemInfoBreakdown(
    val totalBytes: Long?,
    val availableBytes: Long?,
    val cachedBytes: Long?,
    val swapTotalBytes: Long?,
    val swapUsedBytes: Long?,
)

object MemInfoParser {
    /** Parses /proc/meminfo. All values are expressed in KiB. */
    fun parse(text: String): MemInfoBreakdown? {
        val values = hashMapOf<String, Long>()
        for (rawLine in text.lineSequence()) {
            val separator = rawLine.indexOf(':')
            if (separator <= 0) continue
            val key = rawLine.substring(0, separator).trim()
            val amount = rawLine.substring(separator + 1)
                .trim()
                .substringBefore(' ')
                .toLongOrNull()
                ?: continue
            values[key] = amount
        }
        if (values.isEmpty()) return null
        fun keyBytes(key: String): Long? = values[key]?.times(1024L)
        fun kilobyte(key: String): Long = values[key] ?: 0L

        val total = keyBytes("MemTotal")
        val available = keyBytes("MemAvailable")
            ?: if (values.containsKey("MemFree")) {
                // Best-effort fallback for old kernels without MemAvailable.
                (kilobyte("MemFree") + kilobyte("Buffers") + kilobyte("Cached")).times(1024L)
            } else {
                null
            }
        val cache = if (values.containsKey("Cached") || values.containsKey("Buffers")) {
            (kilobyte("Buffers") + kilobyte("Cached") +
                kilobyte("SReclaimable") - kilobyte("Shmem")).coerceAtLeast(0L) * 1024L
        } else {
            null
        }
        val swapTotal = if (values.containsKey("SwapTotal")) kilobyte("SwapTotal") * 1024L else null
        val swapFree = kilobyte("SwapFree") * 1024L
        val swapUsed = swapTotal?.let { (it - swapFree).coerceIn(0L, it) }
        return MemInfoBreakdown(
            totalBytes = total,
            availableBytes = available,
            cachedBytes = cache,
            swapTotalBytes = swapTotal,
            swapUsedBytes = swapUsed,
        )
    }
}

data class CpuInfoFacts(
    val hardware: String?,
    val modelName: String?,
    val processor: String?,
)

object CpuInfoParser {
    fun parse(text: String): CpuInfoFacts {
        val values = hashMapOf<String, String>()
        for (rawLine in text.lineSequence()) {
            val separator = rawLine.indexOf(':')
            if (separator <= 0) continue
            val key = rawLine.substring(0, separator).trim().lowercase()
            val value = rawLine.substring(separator + 1).trim()
            if (value.isNotEmpty() && key !in values) values[key] = value
        }
        return CpuInfoFacts(
            hardware = values["hardware"]?.takeIf(::isMeaningfulHardware),
            modelName = values["model name"]?.takeIf(::isMeaningfulCpuName),
            processor = values["processor"]?.takeIf(::isMeaningfulCpuName),
        )
    }

    private fun isMeaningfulHardware(value: String): Boolean =
        value.isNotBlank() && !value.equals("unknown", ignoreCase = true)

    private fun isMeaningfulCpuName(value: String): Boolean {
        val normalized = value.lowercase()
        if (normalized.isBlank() || normalized == "unknown" || normalized == "0") return false
        return !normalized.contains("aarch64 processor") &&
            !normalized.startsWith("armv8") &&
            !normalized.startsWith("armv7")
    }
}

/** Expands Linux CPU lists such as "0-3,6,8-9" into sorted integer indices. */
fun parseCpuList(text: String?): List<Int> {
    if (text.isNullOrBlank()) return emptyList()
    val result = sortedSetOf<Int>()
    for (token in text.trim().split(',')) {
        val part = token.trim()
        if (part.isEmpty()) continue
        if (part.contains('-')) {
            val bounds = part.split('-')
            val start = bounds.getOrNull(0)?.trim()?.toIntOrNull() ?: continue
            val end = bounds.getOrNull(1)?.trim()?.toIntOrNull() ?: continue
            if (start >= 0 && end >= start && end - start <= 1024) {
                for (index in start..end) result.add(index)
            }
        } else {
            part.toIntOrNull()?.takeIf { it >= 0 }?.let(result::add)
        }
    }
    return result.toList()
}

fun parseLoadAverage(text: String?): Float? =
    text?.trim()?.substringBefore(' ')?.toFloatOrNull()
