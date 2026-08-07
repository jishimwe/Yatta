package com.jpishimwe.yatta.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.comic.ComicSheetContent
import com.jpishimwe.yatta.ui.comic.ComicSheetMode
import com.jpishimwe.yatta.ui.comic.fakeLoadedState
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.library.LibraryScreenContent
import com.jpishimwe.yatta.ui.library.SeriesDetailScreenContent
import com.jpishimwe.yatta.ui.library.fakeLibraryUiStateLoaded
import com.jpishimwe.yatta.ui.library.fakeSeriesDetailUiStateLoaded
import com.jpishimwe.yatta.ui.reader.ReaderScreenContent
import com.jpishimwe.yatta.ui.reader.fakeReaderStateLoaded
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The shared accessibility sweep test-layer-plan.md task 3h asks for: every actionable
 * (semantics-click) node must carry a description a screen reader can announce, and the design
 * system's canonical 48 dp touch target ([YattaShapes.action][com.jpishimwe.yatta.ui.designsystem.YattaShapes],
 * via [CoverActionButton][com.jpishimwe.yatta.ui.designsystem.CoverActionButton]) must actually
 * measure 48 dp.
 *
 * **Scope note on the touch-target half**: this only asserts 48 dp on `CoverActionButton`, the
 * component `YattaShapes.action`'s own KDoc names as the thing that promise is about ("every
 * interactive glyph over art gets this treatment"). A blanket "every clickable node must be >= 48
 * dp" sweep would be **wrong**, not just broader — `PageTracker.kt`'s `GridButton` is a
 * deliberately-documented 44 dp control ("matching the chrome module up top"), a second, real
 * touch-target convention this app uses for floating-glass chrome. Asserting 48 dp against that
 * would be a false failure against a documented design decision, not a real gap.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilitySweepTest {
    @get:Rule
    val compose = createComposeRule()

    /**
     * Every clickable node in the (default, merged) semantics tree must carry text or a
     * `contentDescription` — a node with neither is one TalkBack announces nothing useful for.
     * Uses the merged tree (`onAllNodes`'s default), the same tree `onNodeWithText`/
     * `onNodeWithContentDescription` read everywhere else in this suite — a clickable `Row`
     * wrapping a plain `Text` (`SheetAction`, etc.) merges that text up onto the clickable node
     * itself, so this is checking what TalkBack actually sees, not raw per-node authoring.
     */
    private fun assertEveryClickableNodeCarriesADescription(screenName: String) {
        val nodes = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
        assertTrue("$screenName: expected at least one clickable node to sweep", nodes.isNotEmpty())

        nodes.forEach { node ->
            val config = node.config
            val hasContentDescription =
                config.getOrNull(SemanticsProperties.ContentDescription)?.any {
                    it.isNotBlank()
                } == true
            val hasText =
                config.getOrNull(SemanticsProperties.Text)?.any { it.text.isNotBlank() } == true
            val hasEditableText =
                config.getOrNull(SemanticsProperties.EditableText)?.text?.isNotBlank() == true

            assertTrue(
                "$screenName: clickable node at ${node.boundsInRoot} has neither a " +
                    "contentDescription nor a text label — TalkBack would announce nothing for it",
                hasContentDescription || hasText || hasEditableText,
            )
        }
    }

    @Test
    fun everyClickableNodeInTheLoadedLibraryScreenIsDescribed() {
        compose.setYattaContent {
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
        assertEveryClickableNodeCarriesADescription("LibraryScreenContent")
    }

    @Test
    fun everyClickableNodeInTheLoadedSeriesDetailScreenIsDescribed() {
        compose.setYattaContent {
            SeriesDetailScreenContent(
                uiState = fakeSeriesDetailUiStateLoaded(),
                onComicTap = {},
                onBack = {},
                paletteCache = CoverPaletteCache(),
            )
        }
        assertEveryClickableNodeCarriesADescription("SeriesDetailScreenContent")
    }

    @Test
    fun everyClickableNodeInTheLoadedReaderIsDescribed() {
        compose.setYattaContent {
            ReaderScreenContent(
                state = fakeReaderStateLoaded(),
                onEvent = {},
                loadPage = { index -> PageResult.Failed(index, PageError.MissingEntry) },
                loadCropBounds = { CropBounds.Full },
                loadSpread = {
                    left,
                    _,
                    ->
                    PageResult.Failed(left.coerceAtLeast(0), PageError.MissingEntry)
                },
                thumbnailFile = { null },
                onBack = {},
            )
        }
        assertEveryClickableNodeCarriesADescription("ReaderScreenContent")
    }

    @Test
    fun everyClickableNodeInTheComicSheetViewModeIsDescribed() {
        compose.setYattaContent {
            ComicSheetContent(
                uiState = fakeLoadedState(mode = ComicSheetMode.View),
                onEvent = {},
                onDismiss = {},
                paletteCache = CoverPaletteCache(),
                onRead = {},
            )
        }
        assertEveryClickableNodeCarriesADescription("ComicSheetContent(View)")
    }

    /**
     * [YattaShapes.action][com.jpishimwe.yatta.ui.designsystem.YattaShapes]'s 48 dp promise,
     * measured on a real instance: [SeriesDetailScreenContent]'s (non-match-mode) grid gives every
     * `CoverCard` a `CoverPrimaryAction.Grid`, rendered as a `CoverActionButton`.
     */
    @Test
    fun coverCardsPrimaryActionButtonMeetsTheFortyEightDpTouchTarget() {
        compose.setYattaContent {
            SeriesDetailScreenContent(
                uiState = fakeSeriesDetailUiStateLoaded(),
                onComicTap = {},
                onBack = {},
                paletteCache = CoverPaletteCache(),
            )
        }

        compose
            .onAllNodesWithContentDescription(string(R.string.reader_page_grid_open))
            .onFirst()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
    }
}
