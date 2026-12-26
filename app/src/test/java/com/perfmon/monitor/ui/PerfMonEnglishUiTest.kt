package com.perfmon.monitor.ui

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.perfmon.monitor.MainActivity
import java.time.Duration
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * Separate class so Robolectric applies an English system locale from the very
 * first Activity launch (method-level qualifiers are not reliable once the
 * class-level Chinese sandbox has already started).
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "en-rUS-w393dp-h852dp-xxhdpi")
class PerfMonEnglishUiTest {
    @get:Rule(order = 0)
    val clearPreferencesRule: TestRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                RuntimeEnvironment.getApplication()
                    .getSharedPreferences("perfmon_settings", Context.MODE_PRIVATE)
                    .edit()
                    .clear()
                    .commit()
                base.evaluate()
            }
        }
    }

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun englishSystemLocaleShowsEnglishInterfaceAndSettings() {
        pumpUntilText("Performance overview")
        composeRule.onNodeWithText("Performance overview").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_CPU").performScrollTo().performClick()
        pumpUntilText("CPU details", timeoutMs = 4_000)
        composeRule.onNodeWithText("CPU details").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Language").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Root enhancements").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("language_ENGLISH").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_done").performClick()
        composeRule.waitForIdle()
    }

    private fun pumpUntilText(text: String, timeoutMs: Long = 12_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
            composeRule.mainClock.advanceTimeBy(120)
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(25)
        }
        throw AssertionError("Timed out waiting for \"$text\"")
    }
}
