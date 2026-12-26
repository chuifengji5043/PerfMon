package com.perfmon.monitor.data

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsStoreRobolectricTest {
    @Test
    fun languageAndRootPreferencesSurviveANewStoreInstance() {
        val application = RuntimeEnvironment.getApplication()
        val first = SettingsStore(application)
        first.language = AppLanguage.ENGLISH
        first.rootMode = RootMode.DISABLED
        first.intervalMs = 2_000L

        val second = SettingsStore(application)
        assertEquals(AppLanguage.ENGLISH, second.language)
        assertEquals(RootMode.DISABLED, second.rootMode)
        assertEquals(2_000L, second.intervalMs)

        second.language = AppLanguage.CHINESE
        second.rootMode = RootMode.AUTOMATIC
        second.intervalMs = 500L
        val third = SettingsStore(application)
        assertEquals(AppLanguage.CHINESE, third.language)
        assertEquals(RootMode.AUTOMATIC, third.rootMode)
        assertEquals(500L, third.intervalMs)
    }

    @Test
    fun corruptPreferenceValuesFallBackToDefaults() {
        val application = RuntimeEnvironment.getApplication()
        application.getSharedPreferences("perfmon_settings", 0)
            .edit()
            .putString("app_language", "KLINGON")
            .putString("root_mode", "MAYBE")
            .putLong("sample_interval_ms", 123L)
            .commit()
        val store = SettingsStore(application)
        assertEquals(AppLanguage.SYSTEM, store.language)
        assertEquals(RootMode.AUTOMATIC, store.rootMode)
        assertEquals(SettingsStore.DEFAULT_INTERVAL_MS, store.intervalMs)
    }
}
