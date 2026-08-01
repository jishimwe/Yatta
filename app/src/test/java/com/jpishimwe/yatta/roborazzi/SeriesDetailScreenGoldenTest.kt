package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.library.SeriesDetailScreenContent
import com.jpishimwe.yatta.ui.library.fakeSeriesDetailUiStateLoaded
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written screen golden for `SeriesDetailScreenContent`'s `Loaded` state at real device
 * qualifiers (test-layer-plan.md Task 1) — see `LibraryScreenGoldenTest`'s KDoc for why the
 * generated preview sweep doesn't cover this at any size that matters. All three size classes:
 * the hero + grid header this screen shares with the library screen is exactly the layout the
 * window-adaptivity work touches.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SeriesDetailScreenGoldenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun loaded_tabletLandscape() = captureLoaded()

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_PORTRAIT)
    @Test
    fun loaded_tabletPortrait() = captureLoaded()

    @Config(qualifiers = YattaDeviceQualifiers.PHONE)
    @Test
    fun loaded_phone() = captureLoaded()

    private fun captureLoaded() {
        composeTestRule.setYattaGoldenContent {
            SeriesDetailScreenContent(
                uiState = fakeSeriesDetailUiStateLoaded(),
                onComicTap = {},
                onBack = {},
                paletteCache = CoverPaletteCache(),
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
