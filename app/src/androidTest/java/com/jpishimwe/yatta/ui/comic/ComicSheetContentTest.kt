package com.jpishimwe.yatta.ui.comic

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.setYattaContent
import com.jpishimwe.yatta.ui.string
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `ComicSheetContent` — view, act, edit (per-field lock toggle, reset-to-fetched) and the error
 * state's retry. [fakeLoadedState] is reused rather than inventing parallel fixtures (its own
 * KDoc); its `fetchedValues[Genre] = "Action"` deliberately differs from `fakeMetadata().genre`
 * ("Action, Dark Fantasy"), which is what makes the reset-to-fetched row appear for Genre without
 * any extra fixture work.
 */
@RunWith(AndroidJUnit4::class)
class ComicSheetContentTest {
    @get:Rule
    val compose = createComposeRule()

    private fun setContent(
        uiState: ComicSheetUiState,
        onEvent: (ComicSheetEvent) -> Unit = {},
    ) {
        compose.setYattaContent {
            ComicSheetContent(
                uiState = uiState,
                onEvent = onEvent,
                onDismiss = {},
                paletteCache = CoverPaletteCache(),
                onRead = {},
            )
        }
    }

    @Test
    fun viewModeShowsTheTitleAndAnEditEntryPoint() {
        setContent(fakeLoadedState(mode = ComicSheetMode.View))
        compose.waitForIdle()

        // ComicDisplayName.label(comic, seriesName) reformats the raw "Claymore Vol. 03" title
        // through the series name + volume, joined with an em dash — not the raw title string.
        compose.onNodeWithText("Claymore — Vol. 03").assertIsDisplayed()
        compose.onNodeWithContentDescription(string(R.string.comic_sheet_edit)).assertIsDisplayed()
    }

    @Test
    fun tappingEditDispatchesEnterEdit() {
        val events = mutableListOf<ComicSheetEvent>()
        setContent(fakeLoadedState(mode = ComicSheetMode.View), onEvent = { events += it })

        compose.onNodeWithContentDescription(string(R.string.comic_sheet_edit)).performClick()
        compose.waitForIdle()

        assertTrue(events.contains(ComicSheetEvent.EnterEdit))
    }

    @Test
    fun markAsReadRowDispatchesMarkRead() {
        val events = mutableListOf<ComicSheetEvent>()
        // fakeLoadedState's cwp has no progress (unread), so the tray offers "Mark as read".
        setContent(fakeLoadedState(mode = ComicSheetMode.View), onEvent = { events += it })

        compose.onNodeWithText(string(R.string.cover_actions_mark_read)).performClick()
        compose.waitForIdle()

        assertTrue(events.contains(ComicSheetEvent.MarkRead))
    }

    @Test
    fun editingTheSeriesFieldReportsFieldChanged() {
        val events = mutableListOf<ComicSheetEvent>()
        setContent(fakeLoadedState(mode = ComicSheetMode.Edit), onEvent = { events += it })

        // form.series == "Claymore" — a unique value in this fixture (Title is "Claymore Vol. 03").
        compose.onNodeWithText("Claymore").performTextReplacement("Claymore Renamed")
        compose.waitForIdle()

        assertTrue(
            events.contains(ComicSheetEvent.FieldChanged(MetadataField.Series, "Claymore Renamed")),
        )
    }

    @Test
    fun togglingTheSeriesFieldLockReportsToggleFieldLock() {
        val events = mutableListOf<ComicSheetEvent>()
        setContent(fakeLoadedState(mode = ComicSheetMode.Edit), onEvent = { events += it })

        compose
            .onNodeWithContentDescription(string(R.string.comic_sheet_lock_field, "Series"))
            .performClick()
        compose.waitForIdle()

        assertTrue(events.contains(ComicSheetEvent.ToggleFieldLock(MetadataField.Series)))
    }

    /** Genre's fetched value ("Action") differs from the fixture's form value ("Action, Dark
     * Fantasy"), which is exactly the condition `ComicMetadataTextField` requires to show the
     * reset-to-fetched row at all. */
    @Test
    fun resettingGenreToItsFetchedValueReportsResetFieldToFetched() {
        val events = mutableListOf<ComicSheetEvent>()
        setContent(fakeLoadedState(mode = ComicSheetMode.Edit), onEvent = { events += it })

        compose
            .onNodeWithText(
                string(R.string.comic_sheet_reset_field_inline, "Action"),
            ).performClick()
        compose.waitForIdle()

        assertTrue(events.contains(ComicSheetEvent.ResetFieldToFetched(MetadataField.Genre)))
    }

    @Test
    fun errorStateShowsAMessageAndDispatchesRetry() {
        val events = mutableListOf<ComicSheetEvent>()
        setContent(ComicSheetUiState.Error, onEvent = { events += it })
        compose.waitForIdle()

        compose.onNodeWithText(string(R.string.comic_sheet_load_failed)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.reader_retry)).performClick()
        compose.waitForIdle()

        assertTrue(events.contains(ComicSheetEvent.Retry))
    }
}
