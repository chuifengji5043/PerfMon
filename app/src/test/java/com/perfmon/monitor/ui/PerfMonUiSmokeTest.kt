package com.perfmon.monitor.ui

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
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
 * Launches the real Activity (real ViewModel + sampler) under Robolectric and
 * walks through every unprivileged tab, pause/resume, settings and language
 * switching. Root authorization itself cannot be granted by a host test.
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35], qualifiers = "zh-rCN-w393dp-h852dp-xxhdpi")
class PerfMonUiSmokeTest {
    /**
     * Robolectric keeps SharedPreferences files across tests in one class. Clear
     * them before ActivityScenarioRule starts the Activity so language and root
     * preferences never leak between test cases.
     */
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
    fun overviewLoadsAndEveryUnprivilegedTabOpens() {
        pumpUntilText("性能概览")
        composeRule.onNodeWithText("性能概览").assertIsDisplayed()

        val destinations = listOf(
            "CPU" to "处理器详情",
            "MEMORY" to "内存详情",
            "STORAGE" to "存储详情",
            "NETWORK" to "网络详情",
            "BATTERY" to "电池详情",
            "DEVICE" to "设备与能力",
            "OVERVIEW" to "性能概览",
        )
        destinations.forEach { (tag, heading) ->
            composeRule.onNodeWithTag("tab_$tag").performScrollTo().performClick()
            pumpUntilText(heading, timeoutMs = 4_000)
            composeRule.onNodeWithText(heading).performScrollTo().assertIsDisplayed()
        }
        // PROCESS is only exposed after a successful su grant.
        composeRule.onAllNodesWithTag("tab_PROCESS").assertCountEquals(0)
    }

    @Test
    fun pauseResumeAndSettingsAreInteractive() {
        pumpUntilText("性能概览")
        composeRule.onNodeWithTag("pause_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("已暂停").assertIsDisplayed()
        composeRule.onNodeWithTag("pause_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("实时").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("采样间隔").assertIsDisplayed()
        composeRule.onNodeWithText("语言").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Root 增强").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PerfMon 性能监视器").assertIsDisplayed()
        composeRule.onNodeWithText("知道了").performClick()
        composeRule.waitForIdle()
        pumpUntilText("性能概览")
    }

    @Test
    fun languageSwitchesBetweenChineseAndEnglish() {
        pumpUntilText("性能概览")
        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("language_ENGLISH").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_done").performClick()
        composeRule.waitForIdle()
        pumpUntilText("Performance overview")
        composeRule.onNodeWithText("Performance overview").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("language_CHINESE").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_done").performClick()
        composeRule.waitForIdle()
        pumpUntilText("性能概览")
        composeRule.onNodeWithText("性能概览").assertIsDisplayed()
    }

    /**
     * Robolectric pauses the main looper, so its clock has to be advanced for
     * the ViewModel's 320 ms warm-up delay and interval sampling to run.
     */
    private fun pumpUntilText(text: String, timeoutMs: Long = 12_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
            composeRule.mainClock.advanceTimeBy(120)
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()) return
            Thread.sleep(25)
        }
        throw AssertionError(
            "Timed out waiting for \"$text\". Current semantics:\n" +
                composeRule.onRoot().printToString(maxDepth = 8).take(2_500),
        )
    }
}
