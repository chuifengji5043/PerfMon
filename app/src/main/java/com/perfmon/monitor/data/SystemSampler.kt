package com.perfmon.monitor.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Collects performance data using public Android APIs wherever possible and
 * best-effort /proc or sysfs reads for optional details. Every optional read
 * fails soft: a restricted kernel file never crashes or fakes a measurement.
 */
class SystemSampler(context: Context) {
    private val appContext = context.applicationContext
    private val activityManager: ActivityManager =
        requireNotNull(appContext.getSystemService(ActivityManager::class.java))
    private val batteryManager: BatteryManager =
        requireNotNull(appContext.getSystemService(BatteryManager::class.java))
    private val powerManager: PowerManager =
        requireNotNull(appContext.getSystemService(PowerManager::class.java))
    private val connectivityManager: ConnectivityManager =
        requireNotNull(appContext.getSystemService(ConnectivityManager::class.java))
    private val rootController = RootController(appContext)
    @Volatile
    private var rootEnhancementEnabled = false

    private data class CoreMeta(
        val index: Int,
        val maxFrequencyKhz: Int?,
    )

    private data class NetworkLink(
        val connected: Boolean,
        val transport: NetworkTransport,
        val downstreamKbps: Int?,
        val upstreamKbps: Int?,
        val metered: Boolean,
    )

    private var initialized = false
    private lateinit var device: DeviceFacts
    private var cores: List<CoreMeta> = emptyList()
    private var processorModel: String = "—"
    private var procStatAvailable = false
    private var maxFrequencyKhz: Int? = null

    private var previousTimeMs = 0L
    private var previousOwnCpuMs = 0L
    private var previousProcStat: ProcStatSnapshot? = null
    private var previousRxBytes = -1L
    private var previousTxBytes = -1L
    private var sessionBaseRxBytes = 0L
    private var sessionBaseTxBytes = 0L

    /** Filesystem-only check; does not prompt for or request root. */
    fun hasRootBinary(): Boolean = rootController.hasSuBinary()

    fun isRootGranted(): Boolean = rootController.granted

    /** Blocking; call on an IO thread. Shows the device root manager prompt if needed. */
    fun requestRootAccess(): RootProbeResult = rootController.requestAccess()

    fun setRootEnhancementEnabled(enabled: Boolean) {
        rootEnhancementEnabled = enabled
    }

    fun sampleRootProcesses(): RootProcessSnapshot? =
        if (rootEnhancementEnabled) rootController.collectProcesses() else null

    fun resetRootProcessTracker() {
        rootController.resetProcessTracker()
    }

    /** Closes the persistent root shell when the ViewModel is cleared. */
    fun close() {
        rootController.close()
    }

    /**
     * Records fresh counter baselines after pausing or entering the foreground.
     * Call on a background thread, then wait briefly before taking the first sample.
     */
    @Synchronized
    fun resetBaselines() {
        ensureInitialized()
        previousTimeMs = SystemClock.elapsedRealtime()
        previousOwnCpuMs = Process.getElapsedCpuTime()
        previousProcStat = readProcStat()
        previousRxBytes = trafficCounter { TrafficStats.getTotalRxBytes() } ?: -1L
        previousTxBytes = trafficCounter { TrafficStats.getTotalTxBytes() } ?: -1L
        if (rootEnhancementEnabled) rootController.resetBaselines()
    }

    @Synchronized
    fun sample(): Snapshot {
        ensureInitialized()
        if (previousTimeMs == 0L) resetBaselines()

        val nowElapsed = SystemClock.elapsedRealtime()
        val elapsedMs = (nowElapsed - previousTimeMs).coerceAtLeast(1L)
        val rootMetrics = if (rootEnhancementEnabled) rootController.collectDynamic() else null
        val cpu = sampleCpu(elapsedMs, rootMetrics)
        val memory = sampleMemory(rootMetrics)
        val storage = sampleStorage(rootMetrics)
        val network = sampleNetwork(elapsedMs)
        val battery = sampleBattery()
        previousTimeMs = nowElapsed

        return Snapshot(
            capturedAtMs = System.currentTimeMillis(),
            uptimeMs = nowElapsed,
            cpu = cpu,
            memory = memory,
            storage = storage,
            network = network,
            battery = battery,
            device = device,
        )
    }

    private fun ensureInitialized() {
        if (initialized) return
        initialized = true

        val cpuInfo = readFile("/proc/cpuinfo")?.let(CpuInfoParser::parse)
        val initialProcStat = readProcStat()
        procStatAvailable = initialProcStat?.total != null

        val possibleFromSysfs = parseCpuList(readFile("/sys/devices/system/cpu/possible"))
        val fallbackIndices = (0 until Runtime.getRuntime().availableProcessors()).toList()
        val coreIndices = possibleFromSysfs
            .ifEmpty { initialProcStat?.cores?.keys?.sorted().orEmpty() }
            .ifEmpty { fallbackIndices }
            .ifEmpty { listOf(0) }
        cores = coreIndices.map { index ->
            CoreMeta(index = index, maxFrequencyKhz = readMaxFrequency(index))
        }
        maxFrequencyKhz = cores.mapNotNull { it.maxFrequencyKhz }.maxOrNull()

        val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            validHardware(Build.SOC_MODEL)
        } else {
            null
        }
        val socManufacturer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            validHardware(Build.SOC_MANUFACTURER)
        } else {
            null
        }
        val rawModel = listOf(
            socModel,
            cpuInfo?.modelName,
            cpuInfo?.hardware,
            cpuInfo?.processor,
            validHardware(Build.HARDWARE),
        ).firstOrNull { it != null } ?: "—"
        processorModel = if (
            socManufacturer != null &&
            !rawModel.contains(socManufacturer, ignoreCase = true)
        ) {
            "$socManufacturer $rawModel"
        } else {
            rawModel
        }

        val breakdownReadable = readFile("/proc/meminfo")
            ?.let(MemInfoParser::parse) != null
        val displayMetrics = appContext.resources.displayMetrics
        val manufacturer = friendlyName(Build.MANUFACTURER.ifBlank { "Android" })
        val model = Build.MODEL.ifBlank { "Android" }
        device = DeviceFacts(
            manufacturer = manufacturer,
            model = model,
            androidRelease = Build.VERSION.RELEASE.ifBlank { "—" },
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH.ifBlank { "—" },
            soc = processorModel,
            socManufacturer = socManufacturer,
            hardware = Build.HARDWARE.ifBlank { "—" },
            abis = Build.SUPPORTED_ABIS.joinToString(" / ").ifBlank { "—" },
            displayWidthPx = displayMetrics.widthPixels,
            displayHeightPx = displayMetrics.heightPixels,
            densityDpi = displayMetrics.densityDpi,
            cpuStatsReadable = procStatAvailable,
            memoryDetailReadable = breakdownReadable,
        )

        sessionBaseRxBytes = (trafficCounter { TrafficStats.getTotalRxBytes() } ?: 0L).coerceAtLeast(0L)
        sessionBaseTxBytes = (trafficCounter { TrafficStats.getTotalTxBytes() } ?: 0L).coerceAtLeast(0L)
    }

    private fun sampleCpu(elapsedMs: Long, root: RootMetrics?): CpuSample {
        val ownCpuMs = Process.getElapsedCpuTime()
        val ownDelta = ownCpuMs - previousOwnCpuMs
        val ownUsage = if (ownDelta > 0L) {
            (ownDelta.toDouble() / elapsedMs * 100.0).toFloat().coerceIn(0f, 100f)
        } else {
            0f
        }
        previousOwnCpuMs = ownCpuMs

        // Presence of root metrics alone keeps the mode sticky. A null usage
        // value (first delta after a fresh baseline, or a cached transient
        // failure) shows "—" instead of flashing back to app-only CPU mode.
        val rootCpuActive = root != null
        val currentStat = if (!rootCpuActive && procStatAvailable) readProcStat() else null
        val coreIndices = buildSet {
            addAll(cores.map { it.index })
            addAll(root?.coreUsage?.keys.orEmpty())
            addAll(root?.coreFrequencies?.keys.orEmpty())
            addAll(currentStat?.cores?.keys.orEmpty())
        }.sorted()
        val coreSamples = coreIndices.map { index ->
            val core = cores.firstOrNull { it.index == index }
            val rootFrequency = root?.coreFrequencies?.get(index)
            CpuCoreSample(
                index = index,
                usagePercent = root?.coreUsage?.get(index) ?: if (rootCpuActive) {
                    null
                } else {
                    ProcStatParser.usage(
                        previous = previousProcStat?.cores?.get(index),
                        current = currentStat?.cores?.get(index),
                    )
                },
                currentFrequencyKhz = rootFrequency?.currentKhz ?: readCurrentFrequency(index),
                maxFrequencyKhz = rootFrequency?.maxKhz ?: core?.maxFrequencyKhz,
            )
        }
        val totalUsage = if (rootCpuActive) {
            root?.cpuUsagePercent
        } else {
            ProcStatParser.usage(
                previous = previousProcStat?.total,
                current = currentStat?.total,
            )
        }
        if (currentStat?.total != null) previousProcStat = currentStat

        val currentFrequencies = coreSamples.mapNotNull { it.currentFrequencyKhz }
        val hottestZone = root?.thermalZones?.maxByOrNull { it.temperatureC }
        return CpuSample(
            usagePercent = totalUsage,
            ownUsagePercent = ownUsage,
            globalStatsAvailable = rootCpuActive || procStatAvailable,
            cores = coreSamples,
            averageFrequencyKhz = currentFrequencies.takeIf { it.isNotEmpty() }?.average()?.roundToInt(),
            maxFrequencyKhz = coreSamples.mapNotNull { it.maxFrequencyKhz }.maxOrNull() ?: maxFrequencyKhz,
            loadAverage = root?.loadAverage ?: parseLoadAverage(readFile("/proc/loadavg")),
            model = processorModel,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "—",
            logicalCores = max(max(cores.size, coreSamples.size), Runtime.getRuntime().availableProcessors()),
            frequencyAvailable = currentFrequencies.isNotEmpty(),
            maxThermalC = hottestZone?.temperatureC,
            thermalZones = root?.thermalZones.orEmpty(),
        )
    }

    private fun sampleMemory(root: RootMetrics?): MemorySample {
        val info = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(info)
        val breakdown = root?.memInfo ?: readFile("/proc/meminfo")?.let(MemInfoParser::parse)

        val total = info.totalMem.takeIf { it > 0L }
            ?: breakdown?.totalBytes
            ?: 0L
        val available = (info.availMem.takeIf { it in 0L..total }
            ?: breakdown?.availableBytes
            ?: 0L).coerceIn(0L, total)
        val cached = breakdown?.cachedBytes?.takeIf { it >= 0L }?.coerceAtMost(total)
        val swapTotal = breakdown?.swapTotalBytes
        val swapUsed = breakdown?.swapUsedBytes?.let { used ->
            if (swapTotal != null) used.coerceIn(0L, swapTotal) else used
        }

        return MemorySample(
            totalBytes = total,
            usedBytes = (total - available).coerceAtLeast(0L),
            availableBytes = available,
            cachedBytes = cached,
            swapTotalBytes = swapTotal,
            swapUsedBytes = swapUsed,
            lowMemory = info.lowMemory,
            thresholdBytes = info.threshold,
        )
    }

    private fun sampleStorage(root: RootMetrics?): StorageSample {
        val stats = try {
            StatFs(appContext.filesDir.absolutePath)
        } catch (_: Exception) {
            null
        }
        val total = try {
            stats?.totalBytes ?: 0L
        } catch (_: Exception) {
            0L
        }
        val available = try {
            stats?.availableBytes?.coerceIn(0L, total) ?: 0L
        } catch (_: Exception) {
            0L
        }
        return StorageSample(
            totalBytes = total,
            availableBytes = available,
            usedBytes = (total - available).coerceAtLeast(0L),
            readBytesPerSec = root?.let { it.diskReadBytesPerSec ?: 0L },
            writeBytesPerSec = root?.let { it.diskWriteBytesPerSec ?: 0L },
        )
    }

    private fun sampleNetwork(elapsedMs: Long): NetworkSample {
        val rx = trafficCounter { TrafficStats.getTotalRxBytes() }
        val tx = trafficCounter { TrafficStats.getTotalTxBytes() }
        val supported = rx != null && tx != null

        var rxRate: Long? = null
        var txRate: Long? = null
        if (supported) {
            val currentRx = rx ?: 0L
            val currentTx = tx ?: 0L
            rxRate = if (previousRxBytes < 0L || currentRx < previousRxBytes) {
                0L
            } else {
                (currentRx - previousRxBytes).toDouble().times(1000.0).div(elapsedMs).toLong().coerceAtLeast(0L)
            }
            txRate = if (previousTxBytes < 0L || currentTx < previousTxBytes) {
                0L
            } else {
                (currentTx - previousTxBytes).toDouble().times(1000.0).div(elapsedMs).toLong().coerceAtLeast(0L)
            }
            previousRxBytes = currentRx
            previousTxBytes = currentTx
        }

        val totalRx = rx?.coerceAtLeast(0L) ?: 0L
        val totalTx = tx?.coerceAtLeast(0L) ?: 0L
        val link = readNetworkLink()
        return NetworkSample(
            rxBytesPerSec = rxRate,
            txBytesPerSec = txRate,
            totalRxBytes = totalRx,
            totalTxBytes = totalTx,
            sessionRxBytes = (totalRx - sessionBaseRxBytes).coerceAtLeast(0L),
            sessionTxBytes = (totalTx - sessionBaseTxBytes).coerceAtLeast(0L),
            supported = supported,
            connected = link.connected,
            transport = link.transport,
            downstreamKbps = link.downstreamKbps,
            upstreamKbps = link.upstreamKbps,
            metered = link.metered,
        )
    }

    private fun readNetworkLink(): NetworkLink {
        return try {
            val network = connectivityManager.activeNetwork
                ?: return NetworkLink(false, NetworkTransport.NONE, null, null, false)
            val capabilities = connectivityManager.getNetworkCapabilities(network)
                ?: return NetworkLink(false, NetworkTransport.NONE, null, null, false)
            val transport = when {
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransport.VPN
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
                else -> NetworkTransport.OTHER
            }
            NetworkLink(
                connected = true,
                transport = transport,
                downstreamKbps = capabilities.linkDownstreamBandwidthKbps.takeIf { it > 0 },
                upstreamKbps = capabilities.linkUpstreamBandwidthKbps.takeIf { it > 0 },
                metered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            )
        } catch (_: Exception) {
            NetworkLink(false, NetworkTransport.NONE, null, null, false)
        }
    }

    private fun sampleBattery(): BatterySample {
        val intent = try {
            appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }
        val rawLevel = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val level = when {
            rawLevel >= 0 && scale > 0 -> {
                (rawLevel * 100.0 / scale).roundToInt().coerceIn(0, 100)
            }
            else -> batteryProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                .takeIf { it in 0..100 }
                ?: -1
        }

        val temperatureRaw = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            ?: Int.MIN_VALUE
        val temperature = if (temperatureRaw in -500..1500) temperatureRaw / 10f else null
        val voltageRaw = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, Int.MIN_VALUE)
            ?: Int.MIN_VALUE
        val voltage = voltageRaw.takeIf { it in 500..100_000 }
        val current = batteryProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            .takeIf { it != Int.MIN_VALUE && it != 0 && abs(it) <= 30_000_000 }
        val power = if (current != null && voltage != null) {
            (abs(current).toDouble() * voltage / 1_000_000_000.0).toFloat()
        } else {
            null
        }
        val chargeCounter = batteryProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            .takeIf { it > 0 }
        val thermalStatus = try {
            powerManager.currentThermalStatus
        } catch (_: Exception) {
            PowerManager.THERMAL_STATUS_NONE
        }

        return BatterySample(
            levelPercent = level,
            status = intent?.getIntExtra(
                BatteryManager.EXTRA_STATUS,
                BatteryManager.BATTERY_STATUS_UNKNOWN,
            ) ?: BatteryManager.BATTERY_STATUS_UNKNOWN,
            plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0,
            health = intent?.getIntExtra(
                BatteryManager.EXTRA_HEALTH,
                BatteryManager.BATTERY_HEALTH_UNKNOWN,
            ) ?: BatteryManager.BATTERY_HEALTH_UNKNOWN,
            temperatureC = temperature,
            voltageMv = voltage,
            currentUa = current,
            powerW = power,
            chargeCounterUah = chargeCounter,
            thermalStatus = thermalStatus,
            technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
                ?.trim()
                ?.takeIf { it.isNotEmpty() },
        )
    }

    private fun readProcStat(): ProcStatSnapshot? {
        val text = readFile("/proc/stat") ?: return null
        return ProcStatParser.parse(text)
    }

    private fun readMaxFrequency(index: Int): Int? {
        val base = "/sys/devices/system/cpu/cpu$index/cpufreq"
        return readPositiveInt("$base/cpuinfo_max_freq")
            ?: readPositiveInt("$base/scaling_max_freq")
    }

    private fun readCurrentFrequency(index: Int): Int? {
        val base = "/sys/devices/system/cpu/cpu$index/cpufreq"
        return readPositiveInt("$base/scaling_cur_freq")
            ?: readPositiveInt("$base/cpuinfo_cur_freq")
    }

    private fun readPositiveInt(path: String): Int? =
        readFile(path)?.trim()?.toIntOrNull()?.takeIf { it > 0 }

    private fun readFile(path: String): String? {
        return try {
            val file = File(path)
            if (!file.exists()) return null
            file.readText().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private inline fun trafficCounter(read: () -> Long): Long? {
        return try {
            read().takeIf { it >= 0L }
        } catch (_: Exception) {
            null
        }
    }

    private fun batteryProperty(property: Int): Int {
        return try {
            batteryManager.getIntProperty(property)
        } catch (_: Exception) {
            Int.MIN_VALUE
        }
    }

    private fun validHardware(value: String?): String? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.equals("unknown", ignoreCase = true)) return null
        if (trimmed.equals("none", ignoreCase = true)) return null
        return trimmed
    }

    private fun friendlyName(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return "Android"
        return trimmed.replaceFirstChar { character ->
            if (character.isLowerCase()) character.titlecase(Locale.getDefault()) else character.toString()
        }
    }
}
