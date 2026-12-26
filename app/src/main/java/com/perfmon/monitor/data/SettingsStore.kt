package com.perfmon.monitor.data

import android.content.Context

/** Small, local-only preferences store. PerfMon never sends data off the device. */
class SettingsStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "perfmon_settings",
        Context.MODE_PRIVATE,
    )

    var themeMode: ThemeMode
        get() = runCatching {
            ThemeMode.valueOf(
                preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name,
            )
        }.getOrDefault(ThemeMode.SYSTEM)
        set(value) {
            preferences.edit().putString(KEY_THEME, value.name).apply()
        }

    var intervalMs: Long
        get() = preferences.getLong(KEY_INTERVAL, DEFAULT_INTERVAL_MS)
            .takeIf { it in SUPPORTED_INTERVALS }
            ?: DEFAULT_INTERVAL_MS
        set(value) {
            preferences.edit().putLong(KEY_INTERVAL, value).apply()
        }

    var language: AppLanguage
        get() = runCatching {
            AppLanguage.valueOf(
                preferences.getString(KEY_LANGUAGE, AppLanguage.SYSTEM.name) ?: AppLanguage.SYSTEM.name,
            )
        }.getOrDefault(AppLanguage.SYSTEM)
        set(value) {
            preferences.edit().putString(KEY_LANGUAGE, value.name).apply()
        }

    var rootMode: RootMode
        get() = runCatching {
            RootMode.valueOf(
                preferences.getString(KEY_ROOT_MODE, RootMode.AUTOMATIC.name) ?: RootMode.AUTOMATIC.name,
            )
        }.getOrDefault(RootMode.AUTOMATIC)
        set(value) {
            preferences.edit().putString(KEY_ROOT_MODE, value.name).apply()
        }

    companion object {
        const val DEFAULT_INTERVAL_MS = 1_000L
        val SUPPORTED_INTERVALS = setOf(500L, 1_000L, 2_000L)
        private const val KEY_THEME = "theme_mode"
        private const val KEY_INTERVAL = "sample_interval_ms"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_ROOT_MODE = "root_mode"
    }
}
