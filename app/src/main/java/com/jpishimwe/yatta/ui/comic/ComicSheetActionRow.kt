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

@Composable
fun comicSheetActions(state: ComicSheetUiState.Loaded): List<ComicSheetActionRow> =
    buildList {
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
