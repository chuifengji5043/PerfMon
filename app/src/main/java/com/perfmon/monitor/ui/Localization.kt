package com.perfmon.monitor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import com.perfmon.monitor.data.AppLanguage
import java.util.Locale

enum class ContentLanguage {
    CHINESE,
    ENGLISH,
}

val LocalContentLanguage = staticCompositionLocalOf { ContentLanguage.CHINESE }

/** Resolves the interface language, using the system locale for SYSTEM. */
@Composable
fun resolveContentLanguage(mode: AppLanguage): ContentLanguage = when (mode) {
    AppLanguage.CHINESE -> ContentLanguage.CHINESE
    AppLanguage.ENGLISH -> ContentLanguage.ENGLISH
    AppLanguage.SYSTEM -> {
        val locale = LocalConfiguration.current.locales.takeIf { it.size() > 0 }?.get(0)
            ?: Locale.getDefault()
        if (locale.language.equals("zh", ignoreCase = true)) {
            ContentLanguage.CHINESE
        } else {
            ContentLanguage.ENGLISH
        }
    }
}

/** Inline bilingual text helper; English is selected for English content mode. */
@Composable
fun tr(chinese: String, english: String): String =
    if (LocalContentLanguage.current == ContentLanguage.ENGLISH) english else chinese

@Composable
fun isEnglishContent(): Boolean = LocalContentLanguage.current == ContentLanguage.ENGLISH
