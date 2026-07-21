package com.jpishimwe.yatta.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * One [SheetAction][com.jpishimwe.yatta.ui.designsystem.SheetAction] row in the sheet's
 * [com.jpishimwe.yatta.ui.designsystem.SheetTray] — the read/unread toggle, set-series-cover, and
 * (if convertible) convert. Read is no longer one of these: it's the seeded primary button above the
 * tray. Share/show-in-files are no longer these either: they're glyph circles in the header, next to
 * Edit/Close.
 */
data class ComicSheetActionRow(
    val icon: ImageVector,
    val label: String,
    val enabled: Boolean,
    val event: ComicSheetEvent,
    /** False for a toggle-like action a user might tap more than once without leaving the sheet;
     * true for one that reads as "done here" (convert). */
    val dismissOnClick: Boolean = false,
)

/** Builds the sheet tray's rows: read/unread toggle first (a state to reflect, so tapping it just
 * dispatches the transition, not `dismissOnClick`), then set-series-cover, then convert if the
 * comic's format supports it. */
@Composable
fun comicSheetActions(state: ComicSheetUiState.Loaded): List<ComicSheetActionRow> =
    buildList {
        val completed = state.cwp.progress?.completed == true
        add(
            ComicSheetActionRow(
                icon = YattaIcons.Check,
                label =
                    stringResource(
                        if (completed) {
                            R.string.cover_actions_mark_unread
                        } else {
                            R.string.cover_actions_mark_read
                        },
                    ),
                enabled = true,
                event = if (completed) ComicSheetEvent.MarkUnread else ComicSheetEvent.MarkRead,
            ),
        )
        add(
            ComicSheetActionRow(
                icon = YattaIcons.Image,
                label = stringResource(R.string.cover_actions_set_series_cover),
                enabled = true,
                event = ComicSheetEvent.SetAsSeriesCover,
            ),
        )
        if (state.isConvertible) {
            add(
                ComicSheetActionRow(
                    icon = YattaIcons.Convert,
                    label = stringResource(R.string.convert_to_cbz),
                    enabled = true,
                    event = ComicSheetEvent.Convert,
                    dismissOnClick = true,
                ),
            )
        }
    }

@Composable
internal fun comicSheetReadLabel(readState: ComicSheetReadState): String =
    when (readState) {
        ComicSheetReadState.Read -> stringResource(R.string.comic_sheet_read)
        is ComicSheetReadState.Continue ->
            stringResource(R.string.comic_sheet_continue_page, readState.page)
        ComicSheetReadState.ReadAgain -> stringResource(R.string.comic_sheet_read_again)
    }
