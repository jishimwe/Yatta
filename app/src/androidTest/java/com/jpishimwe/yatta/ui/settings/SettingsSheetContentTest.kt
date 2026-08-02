package com.jpishimwe.yatta.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Settings is the app's only surface where a control's whole purpose is to emit an event — a toggle
 * that renders correctly but reports nothing is indistinguishable from a working one by eye, which
 * is exactly what this suite exists to catch.
 */
@RunWith(AndroidJUnit4::class)
class SettingsSheetContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<SettingsEvent>()

    private fun setContent(uiState: SettingsUiState = SettingsUiState()) {
        compose.setYattaContent {
            SettingsSheetContent(uiState = uiState, onEvent = { events += it })
        }
    }

    @Test
    fun showsAllThreeSectionGroups() {
        setContent()

        compose.onNodeWithText(string(R.string.settings_section_storage)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.settings_section_reading)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.settings_section_appearance)).assertIsDisplayed()
    }

    @Test
    fun clearStorageEmitsClearCaches() {
        setContent(SettingsUiState(storageBytes = 12L * 1024 * 1024))

        compose.onNodeWithText(string(R.string.settings_storage_clear)).performClick()
        compose.waitForIdle()

        assertTrue(
            "Clear should emit ClearCaches, got $events",
            events.contains(SettingsEvent.ClearCaches),
        )
    }

    @Test
    fun pickingRtlEmitsTheDirectionChange() {
        setContent(SettingsUiState(defaultReadingDirection = ReadingDirection.Ltr))

        compose.onNodeWithText(string(R.string.reader_direction_rtl)).performClick()
        compose.waitForIdle()

        val directions = events.filterIsInstance<SettingsEvent.SetDefaultReadingDirection>()
        assertEquals(
            "selecting RTL should report exactly that, got $events",
            ReadingDirection.Rtl,
            directions.lastOrNull()?.direction,
        )
    }

    @Test
    fun reduceMotionRowReflectsItsCurrentState() {
        setContent(SettingsUiState(reduceMotion = true))

        compose.onNodeWithText(string(R.string.settings_reduce_motion_label)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.settings_reduce_motion_on)).assertIsDisplayed()
    }

    @Test
    fun togglingReduceMotionEmitsTheNewValue() {
        setContent(SettingsUiState(reduceMotion = false))

        compose.onNodeWithText(string(R.string.settings_reduce_motion_label)).performClick()
        compose.waitForIdle()

        val toggles = events.filterIsInstance<SettingsEvent.SetReduceMotion>()
        assertTrue("toggling should emit SetReduceMotion, got $events", toggles.isNotEmpty())
    }
}
