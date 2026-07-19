package com.jpishimwe.yatta.ui.comic

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * One [SheetAction][com.jpishimwe.yatta.ui.designsystem.SheetAction] row in [ComicSheetMode.View] —
 * the same rows `comicCoverActions` used to build for `CoverActionsSheet` (D2), minus `EditMetadata`
 * (editing is now the sheet's own mode toggle, not a row that opens another sheet) and
 * MarkRead/MarkUnread (now [ComicSheetReadStatusToggle], a segmented control rather than two
 * one-shot rows — read/unread is a state to reflect, not an action list to pick from).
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

/**
 * [canRead] is whether opening the reader from here is meaningful — false from the reader's own
 * "Comic info…" entry point, where reading the comic already on screen is a no-op the row must not
 * offer at all (task 4, polish-18).
 */
@Composable
fun comicSheetActions(
    state: ComicSheetUiState.Loaded,
    canRead: Boolean,
): List<ComicSheetActionRow> =
    buildList {
        if (canRead) {
            add(
                ComicSheetActionRow(
                    icon = YattaIcons.Play,
                    label = comicSheetReadLabel(comicSheetReadState(state.cwp)),
                    enabled = true,
                    event = ComicSheetEvent.Read,
                    dismissOnClick = true,
                ),
            )
        }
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
private fun comicSheetReadLabel(readState: ComicSheetReadState): String =
    when (readState) {
        ComicSheetReadState.Read -> stringResource(R.string.comic_sheet_read)
        is ComicSheetReadState.Continue ->
            stringResource(R.string.comic_sheet_continue_page, readState.page)
        ComicSheetReadState.ReadAgain -> stringResource(R.string.comic_sheet_read_again)
    }
