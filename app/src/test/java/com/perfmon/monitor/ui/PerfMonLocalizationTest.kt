package com.perfmon.monitor.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.perfmon.monitor.data.AppLanguage
import com.perfmon.monitor.data.ThemeMode
import com.perfmon.monitor.ui.theme.PerfMonTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * Renders every page in English with the full fixture state (including root
 * metrics and processes) and verifies no Chinese UI literal leaked through.
 * A non-lazy scrolling Column composes off-screen rows, so this also audits
 * content below the fold.
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-mdpi")
class PerfMonLocalizationTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun englishModePagesHaveNoChineseUiText() {
        composeRule.setContent {
            PerfMonTheme(ThemeMode.DARK) {
                PerfMonContent(sampleMonitorState(ThemeMode.DARK, AppLanguage.ENGLISH))
            }
        }
        composeRule.waitForIdle()
        val cjk = Regex("[\\u3400-\\u9FFF]")
        val tags = listOf(
            "OVERVIEW", "CPU", "MEMORY", "STORAGE",
            "NETWORK", "BATTERY", "PROCESS", "DEVICE",
        )
        tags.forEach { tag ->
            composeRule.onNodeWithTag("tab_$tag").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(300)
            composeRule.waitForIdle()
            val nodes = composeRule.onAllNodes(
                SemanticsMatcher("all semantics nodes") { true },
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
            val texts = nodes.flatMap { node ->
                buildList {
                    node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.let(::addAll)
                }
            }
            val leaked = texts.filter { cjk.containsMatchIn(it) }.distinct()
            assertTrue("Tab $tag leaked Chinese UI text in English mode: $leaked", leaked.isEmpty())
        }
    }
}
