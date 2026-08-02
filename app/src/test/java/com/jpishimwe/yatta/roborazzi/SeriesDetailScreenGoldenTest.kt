package com.jpishimwe.yatta.roborazzi

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.library.SeriesDetailScreenContent
import com.jpishimwe.yatta.ui.library.fakeComic
import com.jpishimwe.yatta.ui.library.fakeSeriesDetailUiStateLoaded
import com.jpishimwe.yatta.ui.metadata.MatchMode
import com.jpishimwe.yatta.ui.metadata.MatchReviewEntry
import com.jpishimwe.yatta.ui.metadata.MetadataMatchUiState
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

    /**
     * Match mode on the grid (`MatchModeBar` + `MatchModeCoverCard`) — one of Layer 5's
     * named-but-unbuilt gaps (test-layer-plan.md task 5b). This is the state
     * `rememberMatchMode`/`MetadataMatchViewModel` drives once a search result is picked
     * ([MetadataMatchUiState.Review]); the grid behind the now-dismissed search sheet *becomes*
     * the review (`MetadataMatchSheetContent`'s own KDoc). A mix of matched, unmatched and
     * skipped entries — plus one locked field — so every badge state `MatchModeCoverCard` draws
     * shows up in one capture. Entry `comicId`s (0..2) line up with `fakeSeriesDetailUiStateLoaded`'s
     * `fakeComicWithProgress(0..7)`, whose ids are their index.
     */
    @Config(qualifiers = YattaDeviceQualifiers.TABLET_LANDSCAPE)
    @Test
    fun matchMode_tabletLandscape() {
        val review =
            MetadataMatchUiState.Review(
                series =
                    SeriesMetadata(
                        id = "manga-1",
                        title = "Fake Series",
                        coverUrl = null,
                        year = null,
                        author = null,
                        artist = null,
                        status = null,
                        demographic = null,
                        summary = null,
                    ),
                entries =
                    listOf(
                        MatchReviewEntry(
                            comic = fakeComic(0),
                            entry = MatchEntry(comicId = 0L, issueNumber = 1f, matchedVolume = "1"),
                        ),
                        MatchReviewEntry(
                            comic = fakeComic(1),
                            entry =
                                MatchEntry(
                                    comicId = 1L,
                                    issueNumber = 2f,
                                    matchedVolume = null,
                                ),
                        ),
                        MatchReviewEntry(
                            comic = fakeComic(2),
                            entry =
                                MatchEntry(
                                    comicId = 2L,
                                    issueNumber = 3f,
                                    matchedVolume = "3",
                                    skipped = true,
                                ),
                        ),
                    ),
                availableVolumes = listOf("1", "2", "3"),
                isCountSane = true,
                localCount = 8,
                providerCount = 8,
            )
        composeTestRule.setYattaGoldenContent {
            SeriesDetailScreenContent(
                uiState = fakeSeriesDetailUiStateLoaded(),
                onComicTap = {},
                onBack = {},
                paletteCache = CoverPaletteCache(),
                match = MatchMode(state = review, onEvent = {}, onExit = {}),
            )
        }
        composeTestRule.onRoot().captureRoboImage()
    }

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
