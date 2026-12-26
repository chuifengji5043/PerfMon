package com.perfmon.monitor.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.perfmon.monitor.data.AppLanguage
import com.perfmon.monitor.data.ThemeMode
import com.perfmon.monitor.ui.theme.PerfMonTheme
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.LooperMode

/**
 * Renders the production Compose UI with deterministic sample data to PNG via
 * Robolectric Native Graphics. Values come from TestFixtures.kt (synthetic
 * preview state) and are not presented as live device measurements.
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class PerfMonScreenshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun renderEnglishPhoneScreensWithRootPreview() {
        var themeMode by mutableStateOf(ThemeMode.LIGHT)
        val previewState = sampleMonitorState(ThemeMode.LIGHT, AppLanguage.ENGLISH)
        composeRule.setContent {
            PerfMonTheme(themeMode = themeMode) {
                PerfMonContent(
                    state = previewState.copy(themeMode = themeMode),
                    actions = PerfMonActions(onSelectTheme = { themeMode = it }),
                )
            }
        }
        composeRule.waitForIdle()
        capture("en-01-overview-light")

        composeRule.onNodeWithTag("settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_DARK").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_done").performClick()
        composeRule.waitForIdle()
        capture("en-02-overview-dark")

        captureTab("CPU", "CPU details", "en-03-cpu-dark")
        captureTab("MEMORY", "Memory details", "en-04-memory-dark")
        captureTab("STORAGE", "Storage details", "en-05-storage-dark")
        captureTab("NETWORK", "Network details", "en-06-network-dark")
        captureTab("BATTERY", "Battery details", "en-07-battery-dark")
        captureTab("PROCESS", "Processes", "en-08-processes-dark")
        captureTab("DEVICE", "Device & capabilities", "en-09-device-dark")
    }

    @Test
    fun renderChineseOverview() {
        composeRule.setContent {
            PerfMonTheme(ThemeMode.DARK) {
                PerfMonContent(
                    state = sampleMonitorState(ThemeMode.DARK, AppLanguage.CHINESE),
                )
            }
        }
        composeRule.waitForIdle()
        capture("zh-01-overview-dark")
    }

    @Test
    @Config(sdk = [35], qualifiers = "w1280dp-h800dp-mdpi")
    fun renderTabletOverviewWithSideNavigation() {
        composeRule.setContent {
            PerfMonTheme(ThemeMode.DARK) {
                PerfMonContent(
                    state = sampleMonitorState(ThemeMode.DARK, AppLanguage.ENGLISH),
                )
            }
        }
        composeRule.waitForIdle()
        capture("en-10-tablet-overview-dark")
    }

    private fun captureTab(tag: String, heading: String, fileName: String) {
        composeRule.onNodeWithTag("tab_$tag").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithText(heading).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.mainClock.advanceTimeBy(300)
        composeRule.waitForIdle()
        capture(fileName)
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.onActivity { activity ->
            val view = activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            val directory = File("build/screenshots").apply { mkdirs() }
            val file = File(directory, "$name.png")
            FileOutputStream(file).use { output ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            }
            println("PERFMON_SCREENSHOT $name ${bitmap.width}x${bitmap.height} -> ${file.absolutePath}")
        }
    }
}
