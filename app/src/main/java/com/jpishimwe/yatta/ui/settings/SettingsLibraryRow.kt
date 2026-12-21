package com.jpishimwe.yatta.ui.settings

import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFilePath
import com.jpishimwe.yatta.model.GrantLossCause
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.InlineConfirmStrip
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.bidiIsolate
import kotlin.math.roundToInt

/** The SAF volume token for a device's own internal storage — every other token is a removable one. */
internal const val PRIMARY_VOLUME = "primary"

/**
 * [rootLabel]'s path, alone, unless its volume was set to disambiguate it from another root
 * (see [ComicFilePath.rootLabels]) — then the volume prefixes it, translated to a display string
 * for the one token ([PRIMARY_VOLUME]) that has a nicer name than its own raw form.
 */
@Composable
internal fun rootLabelText(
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
internal fun LibraryRow(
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
    scrollState: ScrollState,
    scrollContainerCoordinates: LayoutCoordinates?,
    onDebugDropGrant: (() -> Unit)? = null,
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
                        val comicCountStr =
                            pluralStringResource(
                                R.plurals.manage_libraries_comic_count,
                                stats.comicCount,
                                stats.comicCount,
                            )
                        val seriesCountStr =
                            pluralStringResource(
                                R.plurals.manage_libraries_series_count,
                                stats.seriesCount,
                                stats.seriesCount,
                            )
                        Text(
                            text =
                                stringResource(
                                    R.string.manage_libraries_stats,
                                    comicCountStr,
                                    seriesCountStr,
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
                    if (onDebugDropGrant != null && !canRelink) {
                        SheetIconButton(
                            icon = YattaIcons.Lock,
                            contentDescription =
                                stringResource(R.string.manage_libraries_debug_drop_grant_desc),
                            onClick = onDebugDropGrant,
                        )
                    }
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
                modifier =
                    Modifier.fillMaxWidth().padding(
                        horizontal = Spacing.xl,
                        vertical = Spacing.sm,
                    ),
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
            // Scoped inside the AnimatedVisibility content, not hoisted above it (same discipline
            // as SettingsStorageSection's confirm strip): fully removed from composition on close,
            // so this position state is naturally fresh on every open.
            var stripCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
            val reducedMotion = LocalReducedMotion.current
            LaunchedEffect(stripCoordinates, scrollContainerCoordinates) {
                val strip = stripCoordinates ?: return@LaunchedEffect
                val container = scrollContainerCoordinates ?: return@LaunchedEffect
                // The strip's top-left in the scroll container's own coordinate space already
                // accounts for the current scroll offset (it's where the strip is drawn right
                // now); adding the current scroll value converts that back to an absolute
                // content-relative target scrollTo/animateScrollTo understands.
                val target =
                    (scrollState.value + container.localPositionOf(strip, Offset.Zero).y)
                        .roundToInt()
                scrollState.animateScrollTo(target, if (reducedMotion) snap() else Motion.spatial)
            }
            InlineConfirmStrip(
                body =
                    pluralStringResource(
                        R.plurals.manage_libraries_remove_confirm_body,
                        stats?.comicCount ?: 0,
                        stats?.seriesCount ?: 0,
                        stats?.comicCount ?: 0,
                    ),
                cancelLabel = stringResource(R.string.manage_libraries_cancel),
                confirmLabel = stringResource(R.string.manage_libraries_remove_confirm_action),
                onCancel = onCancelRemove,
                onConfirm = onConfirmRemove,
                modifier =
                    Modifier
                        .padding(horizontal = Spacing.xl, vertical = Spacing.sm)
                        .onGloballyPositioned { stripCoordinates = it },
            )
        }
    }
}
