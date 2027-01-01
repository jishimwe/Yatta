package com.jpishimwe.yatta.ui.library

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The first Compose UI tests in this project. `LibraryScreenContent` has had the testable-content
 * seam the style guide mandates ("Test `FooScreenContent()`, not `FooScreen()`") since Phase 2, and
 * nothing had ever used it.
 *
 * Assertions go through semantics — text and content descriptions — rather than test tags wherever
 * the UI exposes them, so they survive layout refactors and double as an accessibility check: a
 * node these tests cannot find is a node TalkBack cannot announce either.
 */
@RunWith(AndroidJUnit4::class)
class LibraryScreenContentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun setContent(
        uiState: LibraryUiState,
        onSeriesTap: (Long) -> Unit = {},
        onComicTap: (ComicWithProgress) -> Unit = {},
        onAddLibraryRoot: () -> Unit = {},
        onSearchQueryChanged: (String) -> Unit = {},
        onSeeAllRecentlyAdded: () -> Unit = {},
    ) {
        compose.setYattaContent {
            LibraryScreenContent(
                uiState = uiState,
                paletteCache = CoverPaletteCache(),
                onSeriesTap = onSeriesTap,
                onComicTap = onComicTap,
                onAddLibraryRoot = onAddLibraryRoot,
                onRescan = {},
                onSearchQueryChanged = onSearchQueryChanged,
                onSeeAllRecentlyAdded = onSeeAllRecentlyAdded,
            )
        }
    }

    @Test
    fun emptyStateExplainsHowToAddALibrary() {
        setContent(LibraryUiState.Empty)

        compose.onNodeWithText(string(R.string.library_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.library_empty_subtitle)).assertIsDisplayed()
    }

    @Test
    fun emptyStateAddFolderCtaTriggersPickerAndHidesSearch() {
        var addCount = 0
        setContent(LibraryUiState.Empty, onAddLibraryRoot = { addCount++ })

        compose.onNodeWithText(string(R.string.library_search_icon_desc)).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.library_empty_add_folder)).performClick()
        compose.waitForIdle()

        assertEquals(1, addCount)
    }

    @Test
    fun loadedStateShowsTheRecentlyAddedRail() {
        setContent(fakeLibraryUiStateLoaded())

        compose
            .onNodeWithText(string(R.string.library_section_recently_added))
            .assertIsDisplayed()
    }

    /**
     * The fixture supplies six series. "Series 1" deliberately appears more than once — once in the
     * recently-added rail and once in the grid below — so this matches all nodes rather than
     * asserting a single one.
     */
    @Test
    fun loadedStateShowsSeriesFromTheFixture() {
        setContent(fakeLibraryUiStateLoaded())

        compose.onAllNodesWithText("Series 1").onFirst().assertIsDisplayed()
        compose.onAllNodesWithText("Series 6").onFirst().assertIsDisplayed()
    }

    @Test
    fun seeAllOpensTheRecentlyAddedScreen() {
        var seeAllCount = 0
        setContent(fakeLibraryUiStateLoaded(), onSeeAllRecentlyAdded = { seeAllCount++ })

        compose.onNodeWithText(string(R.string.library_see_all)).performClick()
        compose.waitForIdle()

        assertEquals(1, seeAllCount)
    }

    @Test
    fun addLibraryActionIsReachableByItsAccessibilityLabel() {
        var addCount = 0
        setContent(fakeLibraryUiStateLoaded(), onAddLibraryRoot = { addCount++ })

        compose
            .onNodeWithContentDescription(string(R.string.library_add_folder_desc))
            .performClick()
        compose.waitForIdle()

        assertEquals(1, addCount)
    }

    /**
     * Regression guard for the character-scrambling bug the library-search work fixed: the edit
     * buffer is owned by a `TextFieldState` rather than round-tripped through the ViewModel's
     * `StateFlow`. A multi-character query must arrive intact and in order.
     */
    @Test
    fun typingInSearchReportsTheQueryIntact() {
        val reported = mutableListOf<String>()
        setContent(fakeLibraryUiStateLoaded(), onSearchQueryChanged = { reported += it })

        // The resting chrome shows a search pill labelled with library_search_icon_desc as *text*.
        compose.onNodeWithText(string(R.string.library_search_icon_desc)).performClick()
        compose.waitForIdle()

        // Find the editable field by its set-text action rather than by placeholder copy.
        compose.onNode(hasSetTextAction()).performTextInput("berserk")
        compose.waitForIdle()

        assertTrue("search should report a query, got $reported", reported.isNotEmpty())
        assertEquals("the query must arrive unscrambled", "berserk", reported.last())
    }
}
