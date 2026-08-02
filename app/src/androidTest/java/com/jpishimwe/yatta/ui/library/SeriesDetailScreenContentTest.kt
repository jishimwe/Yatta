package com.jpishimwe.yatta.ui.library

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.metadata.MatchMode
import com.jpishimwe.yatta.ui.metadata.MatchReviewEntry
import com.jpishimwe.yatta.ui.metadata.MetadataMatchEvent
import com.jpishimwe.yatta.ui.metadata.MetadataMatchUiState
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `SeriesDetailScreenContent` — the grid, the hero, and match mode (both the bar and per-cover
 * selection). Semantics-first throughout, per the style guide, so `cover_card` stays the shared
 * lookup for both the plain grid and `MatchModeCoverCard`'s wrapped one.
 */
@RunWith(AndroidJUnit4::class)
class SeriesDetailScreenContentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun setContent(
        uiState: SeriesDetailUiState = fakeSeriesDetailUiStateLoaded(),
        onComicTap: (ComicWithProgress) -> Unit = {},
        onBack: () -> Unit = {},
        match: MatchMode? = null,
    ) {
        compose.setYattaContent {
            SeriesDetailScreenContent(
                uiState = uiState,
                onComicTap = onComicTap,
                onBack = onBack,
                paletteCache = CoverPaletteCache(),
                match = match,
            )
        }
    }

    /** [fakeSeriesDetailUiStateLoaded] seeds 8 comics ([fakeComicWithProgress] 0..7) under series 0. */
    private fun review(entryCount: Int = 3) =
        MetadataMatchUiState.Review(
            series =
                SeriesMetadata(
                    id = "manga-1",
                    title = "Series 1",
                    coverUrl = null,
                    year = null,
                    author = null,
                    artist = null,
                    status = null,
                    demographic = null,
                    summary = null,
                ),
            entries =
                (0 until entryCount).map { index ->
                    MatchReviewEntry(
                        comic = fakeComic(index),
                        entry =
                            MatchEntry(
                                comicId = index.toLong(),
                                issueNumber = (index + 1).toFloat(),
                                matchedVolume = "${index + 1}",
                            ),
                    )
                },
            availableVolumes = listOf("1", "2", "3"),
        )

    @Test
    fun loadedStateShowsTheSeriesNameAndEveryCover() {
        setContent()
        compose.waitForIdle()

        compose.onNodeWithText("Series 1").assertIsDisplayed()
        compose.onAllNodesWithTag("cover_card").assertCountEquals(8)
    }

    @Test
    fun tappingACoverReportsThatComic() {
        var tapped: ComicWithProgress? = null
        setContent(onComicTap = { tapped = it })

        compose.onAllNodesWithTag("cover_card").onFirst().performClick()
        compose.waitForIdle()

        assertEquals(0L, tapped?.comic?.id)
    }

    /**
     * All 8 fixture comics are unread ([fakeComicWithProgress]'s progress is always null), so
     * `selectReadTarget` resolves to the first one and the hero's primary label is
     * `series_featured_start` ("Start Reading" — see `HeroActionRow.heroPrimaryLabel`).
     */
    @Test
    fun heroPrimaryActionOpensTheSelectedReadTarget() {
        var tapped: ComicWithProgress? = null
        setContent(onComicTap = { tapped = it })

        compose.onNodeWithText(string(R.string.series_featured_start)).performClick()
        compose.waitForIdle()

        assertEquals(0L, tapped?.comic?.id)
    }

    @Test
    fun backButtonReportsBackOutsideMatchMode() {
        var backCount = 0
        setContent(onBack = { backCount++ })

        compose.onNodeWithContentDescription(string(R.string.reader_back)).performClick()
        compose.waitForIdle()

        assertEquals(1, backCount)
    }

    /**
     * Match mode swaps the corner button's icon/meaning (back -> close-the-mode) and hides the
     * hero's primary action ([SeriesDetailScreenContent]'s `primaryEnabled = review == null` —
     * opening the reader mid-match would silently discard the in-progress session).
     */
    @Test
    fun matchModeShowsTheBarAndSwapsTheCornerButtonToClose() {
        var exitCount = 0
        var backCount = 0
        setContent(
            onBack = { backCount++ },
            match = MatchMode(state = review(), onEvent = {}, onExit = { exitCount++ }),
        )
        compose.waitForIdle()

        // The bar's write-back action is real, matched-mode-only content.
        compose.onNodeWithText(string(R.string.metadata_match_write_back)).assertIsDisplayed()
        // The hero's primary "Start Reading" pill is gone in match mode (primaryEnabled = review
        // == null) — opening the reader mid-match would silently discard the session.
        compose
            .onAllNodesWithText(string(R.string.series_featured_start))
            .assertCountEquals(0)

        compose.onNodeWithContentDescription(string(R.string.metadata_match_close)).performClick()
        compose.waitForIdle()

        assertEquals("close must exit match mode, not navigate back", 1, exitCount)
        assertEquals(0, backCount)
    }

    @Test
    fun tappingACoverInMatchModeTogglesItsInclusion() {
        val events = mutableListOf<MetadataMatchEvent>()
        setContent(match = MatchMode(state = review(), onEvent = { events += it }, onExit = {}))

        compose.onAllNodesWithTag("cover_card").onFirst().performClick()
        compose.waitForIdle()

        assertEquals(listOf(MetadataMatchEvent.ToggleSkip(0L)), events)
    }
}
