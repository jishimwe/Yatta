package com.jpishimwe.yatta.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * Cover long-press actions bottom sheet, mirroring the reader's `PageActionsSheet`. Domain-agnostic
 * over its [items] — the caller (a library series card or a series-detail volume card) supplies
 * the ordered [CoverActionItem]s via [seriesCoverActions] / [comicCoverActions], [title] to anchor
 * the sheet, and [infoDetail] to render the Info row's inline detail (its fields differ between a
 * series and a volume, so the caller — which holds the entity — composes it).
 */
@Composable
fun CoverActionsSheet(
    title: String,
    items: List<CoverActionItem>,
    onAction: (CoverAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    infoDetail: (@Composable () -> Unit)? = null,
) {
    YattaActionSheet(title = title, onDismiss = onDismiss, modifier = modifier) {
        items.forEach { item ->
            when (item.action) {
                CoverAction.Info ->
                    SheetAction(
                        icon = YattaIcons.Info,
                        label = stringResource(R.string.cover_actions_info),
                        enabled = item.enabled,
                        onClick = {},
                        supportingContent = infoDetail,
                    )

                CoverAction.MarkRead ->
                    SheetAction(
                        icon = YattaIcons.MarkRead,
                        label = stringResource(R.string.cover_actions_mark_read),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.MarkRead)
                            onDismiss()
                        },
                    )

                CoverAction.MarkUnread ->
                    SheetAction(
                        icon = YattaIcons.MarkUnread,
                        label = stringResource(R.string.cover_actions_mark_unread),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.MarkUnread)
                            onDismiss()
                        },
                    )

                CoverAction.SetAsSeriesCover ->
                    SheetAction(
                        icon = YattaIcons.Image,
                        label = stringResource(R.string.cover_actions_set_series_cover),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.SetAsSeriesCover)
                            onDismiss()
                        },
                    )

                CoverAction.Convert ->
                    SheetAction(
                        icon = YattaIcons.Convert,
                        label = stringResource(R.string.convert_to_cbz),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.Convert)
                            onDismiss()
                        },
                    )

                CoverAction.EditMetadata ->
                    SheetAction(
                        icon = YattaIcons.Edit,
                        label = stringResource(R.string.metadata_edit_action),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.EditMetadata)
                            onDismiss()
                        },
                    )

                CoverAction.RemoveFromLibrary ->
                    SheetAction(
                        icon = YattaIcons.Delete,
                        label = stringResource(R.string.cover_actions_remove_from_library),
                        enabled = item.enabled,
                        onClick = {},
                    )
            }
        }
    }
}
