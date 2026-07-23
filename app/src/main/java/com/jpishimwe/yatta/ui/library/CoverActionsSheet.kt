package com.jpishimwe.yatta.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetHeader
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor

/**
 * Cover long-press actions bottom sheet, mirroring the reader's `PageActionsSheet`. Domain-agnostic
 * over its [items] — the caller (a library series card or a series-detail volume card) supplies
 * the ordered [CoverActionItem]s via [seriesCoverActions] / [comicCoverActions], plus the sheet's
 * identity: [title], the [cover] art, and the [detail] lines beneath it. The caller composes the
 * last two because it holds the entity, and a series' details differ from a volume's.
 *
 * Built directly on [YattaBottomSheet] + [ObjectSheetHeader] (modal-grammar plan Stage 3) rather
 * than [YattaActionSheet][com.jpishimwe.yatta.ui.designsystem.YattaActionSheet] — this is an
 * *object* sheet (opened by long-pressing a series, answering what/how-far/what-can-I-do), not a
 * task panel, so it shares `ComicSheet`'s header language (seed wash, 72 dp art, `headlineSmall`
 * name) instead of the plain task-panel one.
 *
 * Follows the same action-layout language `ComicSheet` established: [CoverAction.ReadNext] (the one
 * "go do the main thing" action) is a centered, cover-seeded [YattaPrimaryButton] above everything
 * else, keyed off [seedColor]; the read/unread state is a single tray row whose label flips rather
 * than a toggle, since a toggle implies two live options when only one transition is ever available;
 * and the rest of the actions — no settled glyph, all app-specific verbs — sit as labelled rows in a
 * [SheetTray].
 */
@Composable
fun CoverActionsSheet(
    title: String,
    items: List<CoverActionItem>,
    onAction: (CoverAction) -> Unit,
    onDismiss: () -> Unit,
    seedColor: Color,
    modifier: Modifier = Modifier,
    cover: (@Composable () -> Unit)? = null,
    detail: (@Composable ColumnScope.() -> Unit)? = null,
    anchor: ModalAnchor? = null,
) {
    YattaBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        seedColor = seedColor,
        anchor = anchor,
    ) {
        // Closes through the sheet's exit animation rather than yanking the caller's state out from
        // under it — see LocalModalDismissRequest.
        val dismiss = modalDismiss(onDismiss)

        ObjectSheetHeader(
            art = { cover?.invoke() },
            name = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = GlassContentColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            onClose = onDismiss,
            closeContentDescription = stringResource(R.string.metadata_edit_close_desc),
            seedColor = seedColor,
            facts = detail,
        )

        val hasReadActions =
            items.any {
                it.action == CoverAction.MarkRead ||
                    it.action == CoverAction.MarkUnread
            }
        val markReadItem = items.find { it.action == CoverAction.MarkRead }
        val isRead = markReadItem?.enabled == false

        val readNextItem = items.find { it.action == CoverAction.ReadNext }
        if (readNextItem != null) {
            val fill = clampSeedFill(seedColor)
            val onFill = onSeedColor(fill)
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.Center,
            ) {
                YattaPrimaryButton(
                    text = stringResource(R.string.cover_actions_read_next),
                    onClick = {
                        onAction(CoverAction.ReadNext)
                        dismiss()
                    },
                    enabled = readNextItem.enabled,
                    containerColor = fill,
                    contentColor = onFill,
                    modifier = Modifier.widthIn(min = 180.dp),
                )
            }
        }

        SheetTray(
            modifier =
                Modifier.padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.sm,
                ),
        ) {
            if (hasReadActions) {
                SheetAction(
                    icon = YattaIcons.Check,
                    label =
                        stringResource(
                            if (isRead) {
                                R.string.cover_actions_mark_unread
                            } else {
                                R.string.cover_actions_mark_read
                            },
                        ),
                    enabled = true,
                    onClick = {
                        onAction(
                            if (isRead) CoverAction.MarkUnread else CoverAction.MarkRead,
                        )
                    },
                    dense = true,
                )
            }

            items.forEach { item ->
                when (item.action) {
                    CoverAction.MarkRead -> {}
                    CoverAction.MarkUnread -> {}
                    CoverAction.ReadNext -> {}
                    CoverAction.SetAsSeriesCover ->
                        SheetAction(
                            icon = YattaIcons.Image,
                            label = stringResource(R.string.cover_actions_set_series_cover),
                            enabled = item.enabled,
                            onClick = {
                                onAction(CoverAction.SetAsSeriesCover)
                                dismiss()
                            },
                            dense = true,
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
                            dense = true,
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
                            dense = true,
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
                            dense = true,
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
                            dense = true,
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
                            dense = true,
                        )
                }
            }
        }
    }
}
