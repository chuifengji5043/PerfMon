package com.perfmon.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceHistoryTest {
    private fun snapshot(
        cpuUsage: Float? = 25f,
        ownUsage: Float = 2f,
        memoryUsage: Float = 50f,
        storageUsage: Float = 60f,
        rx: Long? = 1024,
        tx: Long? = 256,
        batteryLevel: Int = 80,
        diskRead: Long? = 12_345,
        diskWrite: Long? = 6_789,
    ): Snapshot = Snapshot(
        capturedAtMs = 1_000L,
        uptimeMs = 10_000L,
        cpu = CpuSample(
            usagePercent = cpuUsage,
            ownUsagePercent = ownUsage,
            globalStatsAvailable = cpuUsage != null,
            cores = emptyList(),
            averageFrequencyKhz = null,
            maxFrequencyKhz = null,
            loadAverage = null,
            model = "Test",
            abi = "arm64-v8a",
            logicalCores = 8,
            frequencyAvailable = false,
        ),
        memory = MemorySample(
            totalBytes = 100,
            usedBytes = memoryUsage.toLong(),
            availableBytes = (100 - memoryUsage).toLong(),
            cachedBytes = null,
            swapTotalBytes = null,
            swapUsedBytes = null,
            lowMemory = false,
            thresholdBytes = 10,
        ),
        storage = StorageSample(
            totalBytes = 100,
            availableBytes = (100 - storageUsage).toLong(),
            usedBytes = storageUsage.toLong(),
            readBytesPerSec = diskRead,
            writeBytesPerSec = diskWrite,
        ),
        network = NetworkSample(
            rxBytesPerSec = rx,
            txBytesPerSec = tx,
            totalRxBytes = 1000,
            totalTxBytes = 100,
            sessionRxBytes = 100,
            sessionTxBytes = 10,
            supported = true,
            connected = true,
            transport = NetworkTransport.WIFI,
            downstreamKbps = 1000,
            upstreamKbps = 500,
            metered = false,
        ),
        battery = BatterySample(
            levelPercent = batteryLevel,
            status = 2,
            plugged = 0,
            health = 2,
            temperatureC = 30f,
            voltageMv = 4000,
            currentUa = null,
            powerW = null,
            chargeCounterUah = null,
            thermalStatus = 0,
            technology = "Li-ion",
        ),
        device = DeviceFacts(
            manufacturer = "Test",
            model = "Phone",
            androidRelease = "14",
            sdkInt = 34,
            securityPatch = "2026-01-01",
            soc = "Test SoC",
            socManufacturer = null,
            hardware = "test",
            abis = "arm64-v8a",
            displayWidthPx = 1080,
            displayHeightPx = 2400,
            densityDpi = 420,
            cpuStatsReadable = false,
            memoryDetailReadable = false,
        ),
    )

    @Test
    fun appendUsesOwnCpuWhenGlobalStatsUnavailable() {
        val history = ResourceHistory().append(snapshot(cpuUsage = null, ownUsage = 3.5f))
        assertEquals(listOf(3.5f), history.cpu)
        assertEquals(listOf(50f), history.memory)
        assertEquals(listOf(60f), history.storage)
        assertEquals(listOf(1024f), history.networkRx)
        assertEquals(listOf(256f), history.networkTx)
        assertEquals(listOf(12_345f), history.diskRead)
        assertEquals(listOf(6_789f), history.diskWrite)
        assertEquals(listOf(80f), history.battery)
    }

    @Test
    fun appendPrefersGlobalCpuAndHandlesUnsupportedRates() {
        val history = ResourceHistory().append(
            snapshot(cpuUsage = 33f, ownUsage = 2f, rx = null, tx = null, batteryLevel = -1),
        )
        assertEquals(listOf(33f), history.cpu)
        assertEquals(listOf(0f), history.networkRx)
        assertTrue(history.battery.isEmpty())
    }

    @Test
    fun appendKeepsOnlyTheNewestSamples() {
        var history = ResourceHistory()
        repeat(resourceLimit() + 12) { index ->
            history = history.append(snapshot(memoryUsage = index.toFloat()))
        }
        assertEquals(ResourceHistory.MAX_POINTS, history.memory.size)
        assertEquals((ResourceHistory.MAX_POINTS + 11).toFloat(), history.memory.last())
        assertEquals(12f, history.memory.first())
    }

    @Test
    fun appendRecordsZeroDiskRatesWhenRootMetricsAreAbsent() {
        val history = ResourceHistory().append(
            snapshot(diskRead = null, diskWrite = null),
        )
        assertEquals(listOf(0f), history.diskRead)
        assertEquals(listOf(0f), history.diskWrite)
    }

    private fun resourceLimit() = ResourceHistory.MAX_POINTS
}
