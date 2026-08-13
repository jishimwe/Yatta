package com.jpishimwe.yatta.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.bidiIsolate

/**
 * One [SheetAction][com.jpishimwe.yatta.ui.designsystem.SheetAction] row in the sheet's
 * [com.jpishimwe.yatta.ui.designsystem.SheetTray] — the read/unread toggle, set-series-cover,
 * convert (if convertible), and (where the caller wires them) match-metadata/open-series. Read is
 * no longer one of these: it's the seeded primary button above the tray. Share/show-in-files are
 * no longer these either: they're glyph circles in the header, next to Edit/Close.
 */
data class ComicSheetActionRow(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean,
    val event: ComicSheetEvent,
    /** False for a toggle-like action a user might tap more than once without leaving the sheet;
     * true for one that reads as "done here" (convert) or navigates away (match metadata, open
     * series). */
    val dismissOnClick: Boolean = false,
)

/**
 * Which [ComicSheetEvent]s the tray offers, in order — pure (no Compose, no icons/labels) so
 * whether Match metadata / Open series appear is unit-testable without a Composable context.
 * [hasMatchMetadata]/[hasOpenSeries] reflect whether the *caller* wired the corresponding
 * navigation callback (modal-grammar plan Stage 4, task 13) — the sheet has more than one entry
 * point, and only some of them have a "the comic's series" to route to (the reader's does; the
 * series-detail long-press, already on that series, does not need "open series" at all).
 */
fun comicSheetTrayEvents(
    state: ComicSheetUiState.Loaded,
    hasMatchMetadata: Boolean,
    hasOpenSeries: Boolean,
): List<ComicSheetEvent> =
    buildList {
        val completed = state.cwp.progress?.completed == true
        add(if (completed) ComicSheetEvent.MarkUnread else ComicSheetEvent.MarkRead)
        add(ComicSheetEvent.SetAsSeriesCover)
        if (state.isConvertible) add(ComicSheetEvent.Convert)
        if (hasMatchMetadata) add(ComicSheetEvent.MatchMetadata)
        if (hasOpenSeries) add(ComicSheetEvent.OpenSeries)
    }

/** Resolves [comicSheetTrayEvents] into the rows [SheetTray][com.jpishimwe.yatta.ui.designsystem.SheetTray]
 * renders — icon, label, and whether the row dismisses the sheet on tap. */
@Composable
fun comicSheetActions(
    state: ComicSheetUiState.Loaded,
    hasMatchMetadata: Boolean = false,
    hasOpenSeries: Boolean = false,
): List<ComicSheetActionRow> =
    comicSheetTrayEvents(state, hasMatchMetadata, hasOpenSeries).map { event ->
        when (event) {
            ComicSheetEvent.MarkRead ->
                ComicSheetActionRow(
                    icon = YattaIcons.Check,
                    label = stringResource(R.string.cover_actions_mark_read),
                    enabled = true,
                    event = event,
                )
            ComicSheetEvent.MarkUnread ->
                ComicSheetActionRow(
                    icon = YattaIcons.Check,
                    label = stringResource(R.string.cover_actions_mark_unread),
                    enabled = true,
                    event = event,
                )
            ComicSheetEvent.SetAsSeriesCover ->
                ComicSheetActionRow(
                    icon = YattaIcons.Image,
                    label = stringResource(R.string.cover_actions_set_series_cover),
                    enabled = true,
                    event = event,
                )
            ComicSheetEvent.Convert ->
                ComicSheetActionRow(
                    icon = YattaIcons.Convert,
                    label = stringResource(R.string.convert_to_cbz),
                    enabled = true,
                    event = event,
                    dismissOnClick = true,
                )
            ComicSheetEvent.MatchMetadata ->
                ComicSheetActionRow(
                    icon = YattaIcons.FindMetadata,
                    label = stringResource(R.string.cover_actions_match_metadata),
                    enabled = true,
                    event = event,
                    dismissOnClick = true,
                )
            ComicSheetEvent.OpenSeries ->
                ComicSheetActionRow(
                    icon = YattaIcons.CaretRight,
                    label = stringResource(R.string.cover_actions_open_series),
                    enabled = true,
                    event = event,
                    dismissOnClick = true,
                )
            else ->
                error(
                    "comicSheetTrayEvents never emits $event — every tray-worthy event has a " +
                        "branch above",
                )
        }
    }

@Composable
internal fun comicSheetReadLabel(readState: ComicSheetReadState): String =
    when (readState) {
        ComicSheetReadState.Read -> stringResource(R.string.comic_sheet_read)
        is ComicSheetReadState.Continue ->
            // Isolated whole, same as the hero's resume label — a trailing page number is a neutral
            // an RTL container will otherwise reorder away from its words (#46).
            bidiIsolate(stringResource(R.string.comic_sheet_continue_page, readState.page))
        ComicSheetReadState.ReadAgain -> stringResource(R.string.comic_sheet_read_again)
    }
