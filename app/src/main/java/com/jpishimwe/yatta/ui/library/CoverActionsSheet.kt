package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaSlidingPillToggle
import com.jpishimwe.yatta.ui.designsystem.modalDismiss

/**
 * Cover long-press actions bottom sheet, mirroring the reader's `PageActionsSheet`. Domain-agnostic
 * over its [items] — the caller (a library series card or a series-detail volume card) supplies
 * the ordered [CoverActionItem]s via [seriesCoverActions] / [comicCoverActions], plus the sheet's
 * identity: [title], the [cover] art, and the [detail] lines beneath it. The caller composes the
 * last two because it holds the entity, and a series' details differ from a volume's.
 *
 * Identity is a header rather than an `Info` row: the row it replaces had an empty `onClick` and sat
 * in the action list looking tappable. See [YattaActionSheet].
 */
@Composable
fun CoverActionsSheet(
    title: String,
    items: List<CoverActionItem>,
    onAction: (CoverAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    cover: (@Composable () -> Unit)? = null,
    detail: (@Composable ColumnScope.() -> Unit)? = null,
    anchor: ModalAnchor? = null,
) {
    YattaActionSheet(
        title = title,
        onDismiss = onDismiss,
        modifier = modifier,
        leading = cover,
        supporting = detail,
        anchor = anchor,
    ) {
        // Closes through the sheet's exit animation rather than yanking the caller's state out from
        // under it — see LocalModalDismissRequest.
        val dismiss = modalDismiss(onDismiss)

        val hasReadActions =
            items.any {
                it.action == CoverAction.MarkRead ||
                    it.action == CoverAction.MarkUnread
            }
        val markReadItem = items.find { it.action == CoverAction.MarkRead }

        if (hasReadActions) {
            val isRead = markReadItem?.enabled == false

            YattaSlidingPillToggle(
                options = listOf(false, true),
                selectedOption = isRead,
                onOptionSelected = { selectRead ->
                    if (selectRead) {
                        onAction(CoverAction.MarkRead)
                    } else {
                        onAction(CoverAction.MarkUnread)
                    }
                },
                labelProvider = { selectRead ->
                    stringResource(
                        if (selectRead) {
                            R.string.cover_actions_status_read
                        } else {
                            R.string.cover_actions_status_unread
                        },
                    )
                },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        }

        items.forEach { item ->
            when (item.action) {
                CoverAction.MarkRead -> {}
                CoverAction.MarkUnread -> {}
                CoverAction.SetAsSeriesCover ->
                    SheetAction(
                        icon = YattaIcons.Image,
                        label = stringResource(R.string.cover_actions_set_series_cover),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.SetAsSeriesCover)
                            dismiss()
                        },
                    )

                CoverAction.Convert ->
                    SheetAction(
                        icon = YattaIcons.Convert,
                        label = stringResource(R.string.convert_to_cbz),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.Convert)
                            dismiss()
                        },
                    )

                CoverAction.EditMetadata ->
                    SheetAction(
                        icon = YattaIcons.Edit,
                        label = stringResource(R.string.metadata_edit_action),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.EditMetadata)
                            dismiss()
                        },
                    )

                CoverAction.MatchMetadata ->
                    SheetAction(
                        icon = YattaIcons.FindMetadata,
                        label = stringResource(R.string.cover_actions_match_metadata),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.MatchMetadata)
                            dismiss()
                        },
                    )

                CoverAction.ReadNext ->
                    SheetAction(
                        icon = YattaIcons.Play,
                        label = stringResource(R.string.cover_actions_read_next),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.ReadNext)
                            dismiss()
                        },
                    )

                CoverAction.OpenSeries ->
                    SheetAction(
                        icon = YattaIcons.CaretRight,
                        label = stringResource(R.string.cover_actions_open_series),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.OpenSeries)
                            dismiss()
                        },
                    )

                CoverAction.RescanSeries ->
                    SheetAction(
                        icon = YattaIcons.Refresh,
                        label = stringResource(R.string.cover_actions_rescan_series),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.RescanSeries)
                            dismiss()
                        },
                    )
            }
        }
    }
}
