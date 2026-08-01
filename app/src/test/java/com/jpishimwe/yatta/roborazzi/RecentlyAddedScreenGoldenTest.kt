package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.library.RecentlyAddedScreenContent
import com.jpishimwe.yatta.ui.library.RecentlyAddedUiState
import com.jpishimwe.yatta.ui.library.fakeSeries
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written screen golden for `RecentlyAddedScreenContent`'s `Loaded` state (test-layer-plan.md
 * Task 1) — see `LibraryScreenGoldenTest`'s KDoc for why the generated preview sweep doesn't cover
 * this at any size that matters. Pinned at the primary qualifier plus phone rather than all three:
 * it's the same `CoverCard` grid as the library screen (already covered at all three there), so the
 * marginal risk a tablet-portrait golden would catch here specifically is low.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RecentlyAddedScreenGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun loaded_tabletLandscape() = captureLoaded()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun loaded_phone() = captureLoaded()

    private fun captureLoaded() {
        composeTestRule.setYattaGoldenContent {
            RecentlyAddedScreenContent(
                uiState = RecentlyAddedUiState.Loaded(series = List(6) { fakeSeries(it) }),
                onBack = {},
                onSeriesTap = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
