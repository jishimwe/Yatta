package com.jpishimwe.yatta.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet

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
                        icon = Icons.Filled.Info,
                        label = stringResource(R.string.cover_actions_info),
                        enabled = item.enabled,
                        onClick = {},
                        supportingContent = infoDetail,
                    )

                CoverAction.MarkRead ->
                    SheetAction(
                        icon = Icons.Filled.CheckCircle,
                        label = stringResource(R.string.cover_actions_mark_read),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.MarkRead)
                            onDismiss()
                        },
                    )

                CoverAction.MarkUnread ->
                    SheetAction(
                        icon = Icons.Filled.RadioButtonUnchecked,
                        label = stringResource(R.string.cover_actions_mark_unread),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.MarkUnread)
                            onDismiss()
                        },
                    )

                CoverAction.SetAsSeriesCover ->
                    SheetAction(
                        icon = Icons.Filled.Image,
                        label = stringResource(R.string.cover_actions_set_series_cover),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.SetAsSeriesCover)
                            onDismiss()
                        },
                    )

                CoverAction.Convert ->
                    SheetAction(
                        icon = Icons.Filled.Autorenew,
                        label = stringResource(R.string.convert_to_cbz),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.Convert)
                            onDismiss()
                        },
                    )

                CoverAction.EditMetadata ->
                    SheetAction(
                        icon = Icons.Filled.Edit,
                        label = stringResource(R.string.metadata_edit_action),
                        enabled = item.enabled,
                        onClick = {
                            onAction(CoverAction.EditMetadata)
                            onDismiss()
                        },
                    )

                CoverAction.RemoveFromLibrary ->
                    SheetAction(
                        icon = Icons.Filled.Delete,
                        label = stringResource(R.string.cover_actions_remove_from_library),
                        enabled = item.enabled,
                        onClick = {},
                    )
            }
        }
    }
}
