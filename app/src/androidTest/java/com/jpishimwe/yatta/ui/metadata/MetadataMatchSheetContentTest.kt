package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.library.fakeSeries
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The last of the plan's Layer 3 suites. `MetadataMatchSheetContent` is the search half of the
 * de-navigated match flow (polish-17) — a task panel whose entire job is to turn typing and taps
 * into [MetadataMatchEvent]s, so a control that renders but reports nothing looks identical by eye.
 *
 * Complements `MetadataMatchSheetGoldenTest`, which pins how this sheet *looks*; this pins what it
 * *does*.
 */
@RunWith(AndroidJUnit4::class)
class MetadataMatchSheetContentTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<MetadataMatchEvent>()

    private fun result(
        id: String,
        title: String,
        year: Int? = 2019,
    ) = SeriesMetadata(
        id = id,
        title = title,
        coverUrl = null,
        year = year,
        author = "Author Name",
        artist = "Artist Name",
        status = "Ongoing",
        demographic = "Shounen",
        summary = "A short summary.",
    )

    private fun setContent(uiState: MetadataMatchUiState.Search) {
        compose.setYattaContent {
            MetadataMatchSheetContent(
                uiState = uiState,
                localSeries = fakeSeries(0),
                onEvent = { events += it },
                onDismiss = {},
            )
        }
    }

    /**
     * The header shows the sheet's title and an editable query field. It deliberately does **not**
     * show the local series' *name*: identity comes from the `leading` `SheetCover` plus a
     * `supporting` facts line (`volumeCount · matched`), so asserting a name here would be asserting
     * a UI that does not exist.
     */
    @Test
    fun showsTheSearchTitleAndAnEditableQueryField() {
        setContent(MetadataMatchUiState.Search(query = ""))

        compose.onNodeWithText(string(R.string.metadata_match_title_search)).assertIsDisplayed()
        compose.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    /** State → UI: an existing query must be reflected in the field, not silently dropped. */
    @Test
    fun anExistingQueryIsShownInTheField() {
        setContent(MetadataMatchUiState.Search(query = "Berserk"))

        compose.onNodeWithText("Berserk").assertIsDisplayed()
    }

    @Test
    fun typingReportsTheQuery() {
        compose.setYattaContent {
            // Host mutable query state like the real ViewModel: passing a frozen query = "" causes
            // Android 16 / One UI's IME to emit a trailing reset back to "" after performTextInput.
            var state by remember { mutableStateOf(MetadataMatchUiState.Search(query = "")) }
            MetadataMatchSheetContent(
                uiState = state,
                localSeries = fakeSeries(0),
                onEvent = { event ->
                    events += event
                    if (event is MetadataMatchEvent.QueryChanged) {
                        state = state.copy(query = event.query)
                    }
                },
                onDismiss = {},
            )
        }

        compose.onNode(hasSetTextAction()).performTextInput("berserk")
        compose.waitForIdle()

        val queries = events.filterIsInstance<MetadataMatchEvent.QueryChanged>()
        assertTrue("typing should emit QueryChanged, got $events", queries.isNotEmpty())
        assertEquals("the query must arrive unscrambled", "berserk", queries.last().query)
    }

    @Test
    fun resultsAreListedAndSelectingOneReportsThatResult() {
        val results =
            listOf(result("manga-1", "Fake Series"), result("manga-2", "Fake Series Zero"))
        setContent(MetadataMatchUiState.Search(query = "Fake Series", results = results))

        compose.onNodeWithText("Fake Series Zero").assertIsDisplayed()
        compose.onNodeWithText("Fake Series Zero").performClick()
        compose.waitForIdle()

        val selected = events.filterIsInstance<MetadataMatchEvent.ResultSelected>()
        assertEquals(
            "tapping a result should report that exact result, got $events",
            "manga-2",
            selected.lastOrNull()?.result?.id,
        )
    }

    /**
     * The "no match" exit added in polish-18 — without it a fruitless search is a dead end, which is
     * exactly the state a user hits most often on an obscure series.
     */
    @Test
    fun anEmptyResultSetExplainsItselfRatherThanShowingNothing() {
        setContent(MetadataMatchUiState.Search(query = "zzzz", results = emptyList()))

        compose.onNodeWithText(string(R.string.metadata_match_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.metadata_match_empty_subtitle)).assertIsDisplayed()
    }

    @Test
    fun searchFailureSurfacesTheError() {
        setContent(MetadataMatchUiState.Search(query = "x", error = "offline"))

        compose.onNodeWithText(string(R.string.metadata_match_error, "offline")).assertIsDisplayed()
    }
}
