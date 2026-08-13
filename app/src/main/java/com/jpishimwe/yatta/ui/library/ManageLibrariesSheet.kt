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
import com.jpishimwe.yatta.model.GrantLossCause
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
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
import com.jpishimwe.yatta.ui.designsystem.bidiIsolate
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
    libraryHealth: Map<Long, LibraryHealth> = emptyMap(),
    onRelink: (Library) -> Unit = {},
    relinkError: String? = null,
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
            // Computed once for the whole list, not per row: disambiguation is a property of the
            // set (issue #19) — a single root's URI can't know it collides with another root's.
            val rootLabels =
                remember(libraries) { ComicFilePath.rootLabels(libraries.map { it.rootUri }) }

            libraries.zip(rootLabels).forEach { (library, rootLabel) ->
                LibraryRow(
                    library = library,
                    rootLabel = rootLabel,
                    stats = libraryStats[library.id],
                    health = libraryHealth[library.id],
                    isPendingRemoval = pendingRemovalId == library.id,
                    onRescan = { onRescan(library) },
                    onRelink = { onRelink(library) },
                    onRequestRemove = { pendingRemovalId = library.id },
                    onCancelRemove = { pendingRemovalId = null },
                    onConfirmRemove = {
                        onRemove(library.id)
                        pendingRemovalId = null
                    },
                )
            }
        }

        // Sheet-scoped rather than per-row: the clash names the *other* root, so it is a statement
        // about the list, not about the row whose button was pressed.
        if (relinkError != null) {
            Text(
                text = stringResource(R.string.manage_libraries_relink_clash, relinkError),
                style = MaterialTheme.typography.bodySmall,
                color = GlassErrorColor,
                modifier =
                    Modifier.fillMaxWidth().padding(
                        horizontal = Spacing.lg,
                        vertical = Spacing.sm,
                    ),
            )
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

/** The SAF volume token for a device's own internal storage — every other token is a removable one. */
private const val PRIMARY_VOLUME = "primary"

/**
 * [rootLabel]'s path, alone, unless its volume was set to disambiguate it from another root
 * (see [ComicFilePath.rootLabels]) — then the volume prefixes it, translated to a display string
 * for the one token ([PRIMARY_VOLUME]) that has a nicer name than its own raw form.
 */
@Composable
private fun rootLabelText(
    rootLabel: ComicFilePath.RootLabel?,
    fallback: String,
): String {
    val label = rootLabel ?: return fallback
    val volume =
        when (label.volume) {
            null -> return label.path
            PRIMARY_VOLUME -> stringResource(R.string.manage_libraries_root_internal)
            else -> label.volume
        }
    // Both halves isolated: a volume name and a path are values, and the "/" between them is a
    // neutral that an RTL paragraph would otherwise be free to reorder around them (#46).
    return stringResource(
        R.string.manage_libraries_root_volume,
        bidiIsolate(volume),
        bidiIsolate(label.path),
    )
}

@Composable
private fun LibraryRow(
    library: Library,
    rootLabel: ComicFilePath.RootLabel?,
    stats: LibraryStats?,
    health: LibraryHealth?,
    isPendingRemoval: Boolean,
    onRescan: () -> Unit,
    onRelink: () -> Unit,
    onRequestRemove: () -> Unit,
    onCancelRemove: () -> Unit,
    onConfirmRemove: () -> Unit,
) {
    val grantMissing = health as? LibraryHealth.GrantMissing
    // An unmounted volume is the one unreachable cause with no user action behind it: its folder
    // cannot appear in the picker, and the root heals itself when the drive comes back. Offering
    // Reconnect there would be a dead end, so that case keeps Rescan and gets only the notice.
    val canRelink = grantMissing != null && grantMissing.cause != GrantLossCause.VolumeUnmounted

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
                                    // Isolated for the same reason as the storage sizes (#46): a
                                    // relative-time phrase dropped into an RTL paragraph otherwise
                                    // comes apart from the "added" it belongs to.
                                    bidiIsolate(
                                        DateUtils
                                            .getRelativeTimeSpanString(
                                                library.addedAt,
                                                System.currentTimeMillis(),
                                                DateUtils.DAY_IN_MILLIS,
                                            ).toString(),
                                    ),
                                ),
                        )
                    }
                    Text(
                        text = rootLabelText(rootLabel, fallback = library.rootUri),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            trailingContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    // Rescanning a root with no grant just fails — offer the only action that can
                    // actually change the situation instead.
                    if (canRelink) {
                        SheetIconButton(
                            icon = YattaIcons.FolderOpen,
                            contentDescription =
                                stringResource(R.string.manage_libraries_relink_desc),
                            onClick = onRelink,
                        )
                    } else {
                        SheetIconButton(
                            icon = YattaIcons.Refresh,
                            contentDescription =
                                stringResource(R.string.manage_libraries_rescan_desc),
                            onClick = onRescan,
                        )
                    }
                    SheetIconButton(
                        icon = YattaIcons.Delete,
                        contentDescription = stringResource(R.string.manage_libraries_remove_desc),
                        onClick = onRequestRemove,
                    )
                }
            },
        )

        // Always visible while the grant is gone — this is the one state where the row's covers
        // lie about what the app can actually do, so it is not something to hide behind a tap.
        if (grantMissing != null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            when (grantMissing.cause) {
                                GrantLossCause.RestoredFromBackup ->
                                    R.string.manage_libraries_health_restored
                                GrantLossCause.VolumeUnmounted ->
                                    R.string.manage_libraries_health_unmounted
                                GrantLossCause.Unknown ->
                                    R.string.manage_libraries_health_unknown
                            },
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassErrorColor,
                )
                if (canRelink) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        YattaTonalButton(
                            text = stringResource(R.string.manage_libraries_relink),
                            onClick = onRelink,
                        )
                    }
                }
            }
        }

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
