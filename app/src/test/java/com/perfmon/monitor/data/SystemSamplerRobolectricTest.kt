package com.perfmon.monitor.data

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Runs the real sampler against Robolectric's Android framework shadows to
 * catch API-level exceptions in the data layer without needing an emulator.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SystemSamplerRobolectricTest {
    @Test
    fun samplesAndroidFrameworkDataWithoutRequiringRestrictedFiles() {
        val application = RuntimeEnvironment.getApplication()
        val sampler = SystemSampler(application)
        sampler.resetBaselines()

        val snapshot = sampler.sample()

        assertNotNull(snapshot.device)
        assertTrue(snapshot.device.manufacturer.isNotBlank())
        assertTrue(snapshot.device.androidRelease.isNotBlank())
        assertTrue(snapshot.device.abis.isNotBlank())
        assertTrue(snapshot.cpu.logicalCores >= 1)
        assertTrue(snapshot.cpu.model.isNotBlank())
        assertTrue(snapshot.memory.totalBytes >= 0)
        assertTrue(snapshot.memory.availableBytes >= 0)
        assertTrue(snapshot.storage.totalBytes >= 0)
        assertTrue(snapshot.storage.availableBytes >= 0)
        assertTrue(snapshot.network.sessionRxBytes >= 0)
        assertTrue(snapshot.network.sessionTxBytes >= 0)
        assertTrue(snapshot.battery.thermalStatus >= 0)
        assertTrue(snapshot.uptimeMs >= 0)
        // Optional kernel files must fail soft instead of throwing on a locked-down device.
        assertTrue(snapshot.cpu.ownUsagePercent in 0f..100f)
    }
}
