package com.jpishimwe.yatta.ui.library

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.modalDismiss

/**
 * Lists every watched root with its facts, a human-readable path, and a per-root rescan/remove,
 * plus an entry to add another. The "Add" FAB in the top cluster still adds directly — this sheet
 * is where a root, once added, gets reviewed, rescanned, or removed.
 *
 * Removing a root only drops its Room entry (FK cascade clears its series/comics/covers); the
 * user's files on disk are never touched — the one thing the old confirm dialog said that this
 * sheet's [libraryStats] now lets the inline confirm say with actual numbers (task 20/23,
 * polish-18). Confirming is an inline strip under the row rather than a second `YattaDialog`: a
 * dialog stacks a second scrim and a second `PredictiveBackHandler` over an already-open sheet,
 * and Back would have to resolve between them. **This removes the last `YattaDialog` caller** —
 * the component stays in place for future use, per its own doc.
 */
@Composable
fun ManageLibrariesSheet(
    libraries: List<Library>,
    libraryStats: Map<Long, LibraryStats>,
    onRemove: (Long) -> Unit,
    onRescan: (Library) -> Unit,
    onAddLibraryRoot: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    var pendingRemovalId by remember { mutableStateOf<Long?>(null) }

    YattaActionSheet(
        title = stringResource(R.string.manage_libraries_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        // Closes through the sheet's exit animation — see LocalModalDismissRequest.
        val dismiss = modalDismiss(onDismiss)

        if (libraries.isEmpty()) {
            EmptyState(
                icon = YattaIcons.Book,
                title = stringResource(R.string.manage_libraries_empty),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            libraries.forEach { library ->
                LibraryRow(
                    library = library,
                    stats = libraryStats[library.id],
                    isPendingRemoval = pendingRemovalId == library.id,
                    onRescan = { onRescan(library) },
                    onRequestRemove = { pendingRemovalId = library.id },
                    onCancelRemove = { pendingRemovalId = null },
                    onConfirmRemove = {
                        onRemove(library.id)
                        pendingRemovalId = null
                    },
                )
            }
        }

        // A task panel's own control, not an imported seeded primary (modal-grammar plan Stage 4,
        // task 14) — "Add folder" used to be the faintest row in the list; it's the one thing
        // this whole panel exists to let you do beyond reviewing what's already there.
        Row(
            modifier =
                Modifier.fillMaxWidth().padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.sm,
                ),
            horizontalArrangement = Arrangement.Center,
        ) {
            YattaTonalButton(
                text = stringResource(R.string.manage_libraries_add),
                onClick = {
                    onAddLibraryRoot()
                    dismiss()
                },
            )
        }
    }
}

@Composable
private fun LibraryRow(
    library: Library,
    stats: LibraryStats?,
    isPendingRemoval: Boolean,
    onRescan: () -> Unit,
    onRequestRemove: () -> Unit,
    onCancelRemove: () -> Unit,
    onConfirmRemove: () -> Unit,
) {
    Column {
        ListItem(
            colors =
                ListItemDefaults.colors(
                    containerColor = Color.Transparent,
                    headlineColor = GlassContentColor,
                    supportingColor = GlassMutedColor,
                    trailingIconColor = GlassContentColor,
                ),
            headlineContent = { Text(library.displayName) },
            supportingContent = {
                Column {
                    if (stats != null) {
                        Text(
                            text =
                                stringResource(
                                    R.string.manage_libraries_stats,
                                    stats.comicCount,
                                    stats.seriesCount,
                                    DateUtils.getRelativeTimeSpanString(
                                        library.addedAt,
                                        System.currentTimeMillis(),
                                        DateUtils.DAY_IN_MILLIS,
                                    ),
                                ),
                        )
                    }
                    Text(
                        text = ComicFilePath.rootLabel(library.rootUri) ?: library.rootUri,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            trailingContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SheetIconButton(
                        icon = YattaIcons.Refresh,
                        contentDescription = stringResource(R.string.manage_libraries_rescan_desc),
                        onClick = onRescan,
                    )
                    SheetIconButton(
                        icon = YattaIcons.Delete,
                        contentDescription = stringResource(R.string.manage_libraries_remove_desc),
                        onClick = onRequestRemove,
                    )
                }
            },
        )

        AnimatedVisibility(visible = isPendingRemoval) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.manage_libraries_remove_confirm_body,
                            stats?.seriesCount ?: 0,
                            stats?.comicCount ?: 0,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                    horizontalArrangement = Arrangement.End,
                ) {
                    YattaTextButton(
                        text = stringResource(R.string.manage_libraries_cancel),
                        onClick = onCancelRemove,
                        contentColor = GlassContentColor,
                    )
                    YattaTextButton(
                        text = stringResource(R.string.manage_libraries_remove_confirm_action),
                        onClick = onConfirmRemove,
                        contentColor = GlassErrorColor,
                    )
                }
            }
        }
    }
}
