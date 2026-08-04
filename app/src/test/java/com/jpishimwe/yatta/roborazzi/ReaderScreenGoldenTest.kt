package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.reader.ReaderScreenContent
import com.jpishimwe.yatta.ui.reader.ReaderUiState
import com.jpishimwe.yatta.ui.reader.fakeReaderStateLoaded
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written screen golden for `ReaderScreenContent`'s `Loaded` state at real device qualifiers
 * (test-layer-plan.md Task 1) — see `LibraryScreenGoldenTest`'s KDoc for why the generated preview
 * sweep doesn't cover this at any size that matters. All three size classes: the reader's
 * spread-vs-single default is itself window-width-driven (window-adaptivity-plan Task 0 + Pillar
 * A), so this is exactly the regression net that plan lacked.
 *
 * `loadPage`/`loadSpread` return a deterministic [PageResult.Failed] rather than throwing —
 * matching `ReaderScreenContentLoadedPreview`'s own choice: Roborazzi's capture rule drives
 * `ReaderPage`'s `produceState` to completion (`waitForIdle`), unlike an IDE preview's single-shot
 * render, so this path IS reached, and a real `PageErrorTile` renders instead of the composable
 * crashing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReaderScreenGoldenTest {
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

    /**
     * [ReaderUiState.Error] — an open-level failure (unreadable archive, unsupported format), one
     * of Layer 5's named-but-unbuilt gaps (test-layer-plan.md task 5b). Only one size class: it's a
     * centred message over black, not layout-sensitive.
     */
    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun error_tabletLandscape() {
        composeTestRule.setYattaGoldenContent {
            ReaderScreenContent(
                state = ReaderUiState.Error(R.string.reader_error_open_failed),
                onEvent = {},
                loadPage = { index -> PageResult.Failed(index, PageError.MissingEntry) },
                loadCropBounds = { CropBounds.Full },
                loadSpread = {
                    leftIndex,
                    _,
                    ->
                    PageResult.Failed(leftIndex, PageError.MissingEntry)
                },
                thumbnailFile = { null },
                onBack = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun captureLoaded() {
        composeTestRule.setYattaGoldenContent {
            ReaderScreenContent(
                state = fakeReaderStateLoaded(),
                onEvent = {},
                loadPage = { index -> PageResult.Failed(index, PageError.MissingEntry) },
                loadCropBounds = { CropBounds.Full },
                loadSpread = {
                    leftIndex,
                    _,
                    ->
                    PageResult.Failed(leftIndex, PageError.MissingEntry)
                },
                thumbnailFile = { null },
                onBack = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
