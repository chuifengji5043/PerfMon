package com.perfmon.monitor.data

/** Visual theme preference persisted between launches. */
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** Interface language preference persisted between launches. */
enum class AppLanguage {
    SYSTEM,
    CHINESE,
    ENGLISH,
}

enum class RootMode {
    AUTOMATIC,
    DISABLED,
}

enum class RootAccessState {
    UNKNOWN,
    CHECKING,
    GRANTED,
    DENIED,
    NOT_ROOT,
    DISABLED,
}

data class RootStatus(
    val state: RootAccessState = RootAccessState.UNKNOWN,
    val suBinaryPresent: Boolean = false,
    /** Raw, non-localized diagnostic code from the su probe. */
    val detail: String? = null,
)

data class ThermalZone(
    val name: String,
    val temperatureC: Float,
)

data class ProcessSample(
    val pid: Int,
    val name: String,
    val uid: Int,
    val rssBytes: Long,
    /** Share of total CPU capacity, or null on the first CPU delta. */
    val cpuPercent: Float?,
)

data class RootProcessSnapshot(
    val totalCount: Int,
    val processes: List<ProcessSample>,
    val updatedAtMs: Long,
)

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    OTHER,
    NONE,
}

data class CpuCoreSample(
    val index: Int,
    val usagePercent: Float?,
    val currentFrequencyKhz: Int?,
    val maxFrequencyKhz: Int?,
)

data class CpuSample(
    /** System-wide utilization. Null when Android does not expose /proc/stat to apps. */
    val usagePercent: Float?,
    /** CPU time used by PerfMon itself, expressed as a share of one core. */
    val ownUsagePercent: Float,
    val globalStatsAvailable: Boolean,
    val cores: List<CpuCoreSample>,
    val averageFrequencyKhz: Int?,
    val maxFrequencyKhz: Int?,
    val loadAverage: Float?,
    val model: String,
    val abi: String,
    val logicalCores: Int,
    val frequencyAvailable: Boolean,
    /** Hottest thermal zone readable through root, when available. */
    val maxThermalC: Float? = null,
    val thermalZones: List<ThermalZone> = emptyList(),
)

data class MemorySample(
    val totalBytes: Long,
    val usedBytes: Long,
    val availableBytes: Long,
    val cachedBytes: Long?,
    val swapTotalBytes: Long?,
    val swapUsedBytes: Long?,
    val lowMemory: Boolean,
    val thresholdBytes: Long,
) {
    val usagePercent: Float
        get() = if (totalBytes > 0) (usedBytes.toDouble() / totalBytes * 100.0).toFloat() else 0f
}

data class StorageSample(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedBytes: Long,
    /** Root-only block-device throughput from /proc/diskstats. */
    val readBytesPerSec: Long? = null,
    val writeBytesPerSec: Long? = null,
) {
    val usagePercent: Float
        get() = if (totalBytes > 0) (usedBytes.toDouble() / totalBytes * 100.0).toFloat() else 0f
}

data class NetworkSample(
    val rxBytesPerSec: Long?,
    val txBytesPerSec: Long?,
    /** Bytes received since boot, as reported by TrafficStats. */
    val totalRxBytes: Long,
    val totalTxBytes: Long,
    /** Bytes moved since this app process started. */
    val sessionRxBytes: Long,
    val sessionTxBytes: Long,
    val supported: Boolean,
    val connected: Boolean,
    val transport: NetworkTransport,
    val downstreamKbps: Int?,
    val upstreamKbps: Int?,
    val metered: Boolean,
) {
    val rateAvailable: Boolean
        get() = supported && rxBytesPerSec != null && txBytesPerSec != null
}

data class BatterySample(
    /** -1 when the platform did not return a level. */
    val levelPercent: Int,
    val status: Int,
    val plugged: Int,
    val health: Int,
    val temperatureC: Float?,
    val voltageMv: Int?,
    val currentUa: Int?,
    /** Estimated from current and voltage; vendors differ in current reporting. */
    val powerW: Float?,
    val chargeCounterUah: Int?,
    val thermalStatus: Int,
    val technology: String?,
)

data class DeviceFacts(
    val manufacturer: String,
    val model: String,
    val androidRelease: String,
    val sdkInt: Int,
    val securityPatch: String,
    val soc: String,
    val socManufacturer: String?,
    val hardware: String,
    val abis: String,
    val displayWidthPx: Int,
    val displayHeightPx: Int,
    val densityDpi: Int,
    val cpuStatsReadable: Boolean,
    val memoryDetailReadable: Boolean,
)

data class Snapshot(
    val capturedAtMs: Long,
    val uptimeMs: Long,
    val cpu: CpuSample,
    val memory: MemorySample,
    val storage: StorageSample,
    val network: NetworkSample,
    val battery: BatterySample,
    val device: DeviceFacts,
)

/** Rolling history used by the live charts. Each series holds at most [MAX_POINTS] samples. */
data class ResourceHistory(
    val cpu: List<Float> = emptyList(),
    val memory: List<Float> = emptyList(),
    val storage: List<Float> = emptyList(),
    val networkRx: List<Float> = emptyList(),
    val networkTx: List<Float> = emptyList(),
    val battery: List<Float> = emptyList(),
    val diskRead: List<Float> = emptyList(),
    val diskWrite: List<Float> = emptyList(),
) {
    fun append(snapshot: Snapshot, limit: Int = MAX_POINTS): ResourceHistory {
        fun List<Float>.plusLimited(value: Float): List<Float> =
            (this + value).takeLast(limit)

        return ResourceHistory(
            cpu = cpu.plusLimited(snapshot.cpu.usagePercent ?: snapshot.cpu.ownUsagePercent),
            memory = memory.plusLimited(snapshot.memory.usagePercent),
            storage = storage.plusLimited(snapshot.storage.usagePercent),
            networkRx = networkRx.plusLimited((snapshot.network.rxBytesPerSec ?: 0L).toFloat()),
            networkTx = networkTx.plusLimited((snapshot.network.txBytesPerSec ?: 0L).toFloat()),
            diskRead = diskRead.plusLimited((snapshot.storage.readBytesPerSec ?: 0L).toFloat()),
            diskWrite = diskWrite.plusLimited((snapshot.storage.writeBytesPerSec ?: 0L).toFloat()),
            battery = if (snapshot.battery.levelPercent >= 0) {
                battery.plusLimited(snapshot.battery.levelPercent.toFloat())
            } else {
                battery
            },
        )
    }

    companion object {
        const val MAX_POINTS = 60
    }
}
