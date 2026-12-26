package com.perfmon.monitor.ui

import android.os.BatteryManager
import android.os.PowerManager
import com.perfmon.monitor.data.AppLanguage
import com.perfmon.monitor.data.BatterySample
import com.perfmon.monitor.data.CpuCoreSample
import com.perfmon.monitor.data.CpuSample
import com.perfmon.monitor.data.DeviceFacts
import com.perfmon.monitor.data.MemorySample
import com.perfmon.monitor.data.NetworkSample
import com.perfmon.monitor.data.NetworkTransport
import com.perfmon.monitor.data.ProcessSample
import com.perfmon.monitor.data.ResourceHistory
import com.perfmon.monitor.data.RootAccessState
import com.perfmon.monitor.data.RootMode
import com.perfmon.monitor.data.RootProcessSnapshot
import com.perfmon.monitor.data.RootStatus
import com.perfmon.monitor.data.Snapshot
import com.perfmon.monitor.data.StorageSample
import com.perfmon.monitor.data.ThermalZone
import com.perfmon.monitor.data.ThemeMode
import kotlin.math.cos
import kotlin.math.sin

/**
 * Deterministic, realistic-looking state for previews and visual render tests.
 * Values are synthetic; live screens use real samples from SystemSampler.
 */
fun sampleMonitorState(
    themeMode: ThemeMode,
    language: AppLanguage = AppLanguage.ENGLISH,
): MonitorUiState {
    val mib = 1024.0 * 1024.0
    val gib = 1024.0 * mib
    val cpuHistory = List(ResourceHistory.MAX_POINTS) { index ->
        (27f + 13f * sin(index * 0.29f) + 7f * sin(index * 0.71f + 1.2f) + 3.5f * sin(index * 0.13f))
            .coerceIn(4f, 96f)
    }
    val memoryHistory = List(ResourceHistory.MAX_POINTS) { index ->
        (51f + 2.1f * sin(index * 0.17f) + 0.8f * cos(index * 0.53f)).coerceIn(0f, 100f)
    }
    val storageHistory = List(ResourceHistory.MAX_POINTS) { index -> 46.1f + index * 0.005f }
    val rxHistory = List(ResourceHistory.MAX_POINTS) { index ->
        ((1.4f + 1.1f * sin(index * 0.36f) + 0.55f * sin(index * 0.83f + 0.6f) + 0.35f * cos(index * 0.15f))
            .coerceAtLeast(0.12f) * mib).toFloat()
    }
    val txHistory = List(ResourceHistory.MAX_POINTS) { index ->
        ((0.18f + 0.11f * sin(index * 0.48f + 1.1f) + 0.06f * cos(index * 0.21f))
            .coerceAtLeast(0.035f) * mib).toFloat()
    }
    val batteryHistory = List(ResourceHistory.MAX_POINTS) { index -> 75f + index * (3f / 59f) }
    val diskReadHistory = List(ResourceHistory.MAX_POINTS) { index ->
        ((0.9f + 0.65f * sin(index * 0.41f) + 0.32f * sin(index * 0.87f + 0.4f))
            .coerceAtLeast(0.08f) * mib).toFloat()
    }
    val diskWriteHistory = List(ResourceHistory.MAX_POINTS) { index ->
        ((0.42f + 0.30f * sin(index * 0.53f + 1.3f) + 0.12f * cos(index * 0.24f))
            .coerceAtLeast(0.04f) * mib).toFloat()
    }

    val totalMemory = (12 * gib).toLong()
    val usedMemory = (totalMemory * memoryHistory.last() / 100f).toLong()
    val totalStorage = (512 * gib).toLong()
    val usedStorage = (totalStorage * storageHistory.last() / 100f).toLong()
    val coreUsage = listOf(14f, 23f, 39f, 58f, 17f, 44f, 31f, 26f)
    val coreFreqs = listOf(1_708_800, 1_900_800, 2_265_600, 2_841_600, 1_804_800, 2_496_000, 2_304_000, 2_150_400)
    val coreMaximums = listOf(2_016_000, 2_016_000, 2_803_200, 3_225_600, 2_016_000, 2_803_200, 2_803_200, 2_496_000)

    val snapshot = Snapshot(
        capturedAtMs = System.currentTimeMillis(),
        uptimeMs = 3L * 86_400_000 + 4L * 3_600_000 + 12L * 60_000 + 33_000,
        cpu = CpuSample(
            usagePercent = cpuHistory.last(),
            ownUsagePercent = 1.4f,
            globalStatsAvailable = true,
            cores = coreUsage.indices.map { index ->
                CpuCoreSample(
                    index = index,
                    usagePercent = coreUsage[index],
                    currentFrequencyKhz = coreFreqs[index],
                    maxFrequencyKhz = coreMaximums[index],
                )
            },
            averageFrequencyKhz = coreFreqs.average().toInt(),
            maxFrequencyKhz = coreMaximums.max(),
            loadAverage = 2.12f,
            model = "Qualcomm Snapdragon 8 Gen 3",
            abi = "arm64-v8a",
            logicalCores = 8,
            frequencyAvailable = true,
            maxThermalC = 41.7f,
            thermalZones = listOf(
                ThermalZone("Cpu-0-usr", 41.7f),
                ThermalZone("Soc thermal", 39.6f),
                ThermalZone("Battery", 33.8f),
            ),
        ),
        memory = MemorySample(
            totalBytes = totalMemory,
            usedBytes = usedMemory,
            availableBytes = totalMemory - usedMemory,
            cachedBytes = (3.1 * gib).toLong(),
            swapTotalBytes = (4 * gib).toLong(),
            swapUsedBytes = (0.6 * gib).toLong(),
            lowMemory = false,
            thresholdBytes = (300 * mib).toLong(),
        ),
        storage = StorageSample(
            totalBytes = totalStorage,
            availableBytes = totalStorage - usedStorage,
            usedBytes = usedStorage,
            readBytesPerSec = diskReadHistory.last().toLong(),
            writeBytesPerSec = diskWriteHistory.last().toLong(),
        ),
        network = NetworkSample(
            rxBytesPerSec = rxHistory.last().toLong(),
            txBytesPerSec = txHistory.last().toLong(),
            totalRxBytes = 182_400_000_000,
            totalTxBytes = 13_700_000_000,
            sessionRxBytes = 24_800_000,
            sessionTxBytes = 2_300_000,
            supported = true,
            connected = true,
            transport = NetworkTransport.WIFI,
            downstreamKbps = 866_000,
            upstreamKbps = 433_000,
            metered = false,
        ),
        battery = BatterySample(
            levelPercent = batteryHistory.last().toInt(),
            status = BatteryManager.BATTERY_STATUS_CHARGING,
            plugged = BatteryManager.BATTERY_PLUGGED_AC,
            health = BatteryManager.BATTERY_HEALTH_GOOD,
            temperatureC = 33.2f,
            voltageMv = 4386,
            currentUa = 1_245_000,
            powerW = 5.46f,
            chargeCounterUah = 3_890_000,
            thermalStatus = PowerManager.THERMAL_STATUS_LIGHT,
            technology = "Li-ion",
        ),
        device = DeviceFacts(
            manufacturer = "Xiaomi",
            model = "14",
            androidRelease = "15",
            sdkInt = 35,
            securityPatch = "2026-11-01",
            soc = "Qualcomm Snapdragon 8 Gen 3",
            socManufacturer = "Qualcomm",
            hardware = "crow",
            abis = "arm64-v8a / armeabi-v7a / armeabi",
            displayWidthPx = 1200,
            displayHeightPx = 2670,
            densityDpi = 460,
            cpuStatsReadable = true,
            memoryDetailReadable = true,
        ),
    )
    return MonitorUiState(
        snapshot = snapshot,
        history = ResourceHistory(
            cpu = cpuHistory,
            memory = memoryHistory,
            storage = storageHistory,
            networkRx = rxHistory,
            networkTx = txHistory,
            battery = batteryHistory,
            diskRead = diskReadHistory,
            diskWrite = diskWriteHistory,
        ),
        sampling = true,
        userPaused = false,
        intervalMs = 1_000L,
        themeMode = themeMode,
        language = language,
        rootMode = RootMode.AUTOMATIC,
        rootStatus = RootStatus(state = RootAccessState.GRANTED, suBinaryPresent = true),
        rootProcesses = RootProcessSnapshot(
            totalCount = 187,
            updatedAtMs = snapshot.capturedAtMs,
            processes = listOf(
                ProcessSample(1234, "system_server", 1000, (812.4 * mib).toLong(), 18.4f),
                ProcessSample(2198, "com.android.systemui", 10191, (436.8 * mib).toLong(), 9.2f),
                ProcessSample(5481, "com.android.chrome", 10211, (691.5 * mib).toLong(), 7.8f),
                ProcessSample(1750, "surfaceflinger", 1000, (182.3 * mib).toLong(), 5.1f),
                ProcessSample(3012, "com.miui.home", 10135, (327.9 * mib).toLong(), 3.4f),
                ProcessSample(6420, "com.tencent.mm", 10234, (568.2 * mib).toLong(), 2.8f),
                ProcessSample(4110, "com.android.phone", 1001, (141.6 * mib).toLong(), 1.9f),
                ProcessSample(882, "logd", 1036, (24.8 * mib).toLong(), 1.2f),
                ProcessSample(7201, "com.android.bluetooth", 1002, (96.4 * mib).toLong(), 0.7f),
                ProcessSample(9904, "com.perfmon.monitor", 10321, (84.7 * mib).toLong(), 1.4f),
                ProcessSample(1522, "media.codec", 1046, (77.9 * mib).toLong(), 0.5f),
                ProcessSample(2740, "netd", 0, (19.2 * mib).toLong(), 0.2f),
            ),
        ),
    )
}
