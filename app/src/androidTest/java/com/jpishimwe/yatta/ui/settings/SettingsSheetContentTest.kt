package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

    private fun setContent(uiState: SettingsUiState = SettingsUiState(settingsLoaded = true)) {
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
    fun clearingThePageCacheEmitsClearPageCache() {
        setContent(
            SettingsUiState(
                pageCacheState = StorageState.Ready(12L * 1024 * 1024),
                coverThumbnailState = StorageState.Ready(1L * 1024 * 1024),
            ),
        )

        // Page cache is the first of the two rows sharing the generic "Clear" label.
        compose.onAllNodesWithText(string(R.string.settings_storage_clear))[0].performClick()
        compose.waitForIdle()

        assertTrue(
            "Clearing the page cache row should emit ClearPageCache, got $events",
            events.contains(SettingsEvent.ClearPageCache),
        )
    }

    @Test
    fun clearingCoverThumbnailsRequiresConfirmationThenEmitsClearCoverThumbnails() {
        setContent(
            SettingsUiState(
                pageCacheState = StorageState.Ready(12L * 1024 * 1024),
                coverThumbnailState = StorageState.Ready(64L * 1024 * 1024),
            ),
        )

        // Cover thumbnails is the second of the two rows sharing the generic "Clear" label.
        compose.onAllNodesWithText(string(R.string.settings_storage_clear))[1].performClick()
        compose.waitForIdle()

        assertTrue(
            "Clear alone (before confirming) must not clear anything yet, got $events",
            events.isEmpty(),
        )

        compose
            .onNodeWithText(string(R.string.settings_storage_cover_thumbnails_confirm_action))
            .performClick()
        compose.waitForIdle()

        assertTrue(
            "Confirming should emit ClearCoverThumbnails, got $events",
            events.contains(SettingsEvent.ClearCoverThumbnails),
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

    /** finding D1/decision D7: the sheet must scroll, not clip, at large font scale. Constraining
     * the content to a short height stands in for `AnchoredGlassSheet`'s cap without needing a real
     * anchored/edge host in this test. */
    @Test
    fun lastGroupIsReachableAtLargeFontScaleEvenWhenHeightIsConstrained() {
        compose.setYattaContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale = 2f)) {
                SettingsSheetContent(
                    uiState = SettingsUiState(),
                    onEvent = { events += it },
                    modifier = Modifier.height(300.dp),
                )
            }
        }

        compose
            .onNodeWithText(string(R.string.settings_reduce_motion_label))
            .performScrollTo()
            .assertIsDisplayed()
    }
}
