package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.library.LibraryScreenContent
import com.jpishimwe.yatta.ui.library.LibraryUiState
import com.jpishimwe.yatta.ui.library.fakeLibraryUiStateLoaded
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Hand-written screen goldens at real device qualifiers (test-layer-plan.md Task 1) — the
 * generated preview sweep pins every screen-level `@Preview` at Compose's 320x470 wrap default,
 * which regression-tests almost nothing for a tablet-first app; `LibraryScreenContentLoadedPreview`
 * is visibly cut off mid-cover-card at that size. `Loaded` is pinned at all three size classes
 * because it's the flagship screen and the one adaptive layout choice here (`GridCells.Adaptive`)
 * actually reflows column count with width; `Loading`/`Empty` are pinned only at the primary
 * qualifier since their content doesn't vary by width in a way the other two qualifiers would catch
 * differently.
 *
 * `@Config(sdk = [34])` per-class: hand-written tests aren't subject to the generated sweep's
 * `robolectricConfig` codegen bug (`app/build.gradle.kts`'s comment on `robolectricConfig.put`),
 * so this is a plain, direct `@Config`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LibraryScreenGoldenTest {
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

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun loading_tabletLandscape() {
        composeTestRule.setYattaGoldenContent {
            LibraryScreenContent(
                uiState = LibraryUiState.Loading,
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun empty_tabletLandscape() {
        composeTestRule.setYattaGoldenContent {
            LibraryScreenContent(
                uiState = LibraryUiState.Empty,
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }

    private fun captureLoaded() {
        composeTestRule.setYattaGoldenContent {
            LibraryScreenContent(
                uiState = fakeLibraryUiStateLoaded(),
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }
}
