package com.jpishimwe.yatta.ui.settings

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.ButtonPadding
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.bidiIsolate
import kotlin.math.roundToInt

/**
 * The settings sheet's storage group (settings-truth-plan A2/D2): two independently sized, cleared
 * rows rather than one number averaging a cheap store and an expensive one. Cover thumbnails is the
 * one that costs a re-extract across the whole library, so it alone gets an inline confirm strip
 * (the `SettingsLibrarySection` precedent, D2) — clearing the page cache is a free recovery tool that
 * wants no gate in front of it. No meter, no budget denominator (D3): each row just states its size
 * and its cost in one line.
 *
 * Coil's own disk cache (fetched MangaDex art) is deliberately left out — small enough not to
 * warrant a third row.
 *
 * [scrollState] and [scrollContainerCoordinates] are [SettingsSheetContent]'s own scrolling
 * `Column` — its `ScrollState` and its laid-out coordinates — threaded down so the confirm strip
 * can scroll itself into view the moment it opens (#21). Against `AnchoredGlassSheet`'s 0.7 height
 * cap the strip can land entirely below the fold with nothing else scrolling it into frame.
 */
@Composable
fun SettingsStorageSection(
    pageCacheState: StorageState,
    coverThumbnailState: StorageState,
    onClearPageCache: () -> Unit,
    onClearCoverThumbnails: () -> Unit,
    scrollState: ScrollState,
    scrollContainerCoordinates: LayoutCoordinates?,
    modifier: Modifier = Modifier,
) {
    var confirmingCoverClear by remember { mutableStateOf(false) }
    val clearPageCacheDescription =
        stringResource(R.string.settings_storage_clear_page_cache_desc)
    val clearCoverThumbnailsDescription =
        stringResource(R.string.settings_storage_clear_cover_thumbnails_desc)

    Column(modifier = modifier.fillMaxWidth()) {
        StorageRow(
            label = stringResource(R.string.settings_storage_page_cache_label),
            cost = stringResource(R.string.settings_storage_page_cache_cost),
            state = pageCacheState,
        ) {
            // C4/N1: nothing else evicts a comic's page cache, so this is the app's one recovery
            // tool for stale pages — it wants a tonal button's weight, and no confirm gate in front
            // of it (unlike the cover-thumbnail row below, which is expensive to undo).
            YattaTonalButton(
                text = stringResource(R.string.settings_storage_clear),
                onClick = onClearPageCache,
                enabled = pageCacheState.isClearable(),
                // Both rows' buttons read "Clear"; without this the two most different destructive
                // actions on the surface announce identically ("Clear, button") to a screen reader.
                // contentDescription wins over the merged Text, so the eye keeps the short word.
                modifier =
                    Modifier.semantics {
                        contentDescription = clearPageCacheDescription
                    },
            )
        }

        StorageRow(
            label = stringResource(R.string.settings_storage_cover_thumbnails_label),
            cost = stringResource(R.string.settings_storage_cover_thumbnails_cost),
            state = coverThumbnailState,
        ) {
            YattaTextButton(
                text = stringResource(R.string.settings_storage_clear),
                onClick = { confirmingCoverClear = true },
                enabled = coverThumbnailState.isClearable(),
                // Matches the tonal Clear above. Both buttons' containers right-align to the same
                // ListItem edge, so unequal content insets (24 dp filled vs a text button's 12 dp)
                // left the two identical words visibly out of line by 12 dp.
                contentPadding = ButtonPadding,
                modifier =
                    Modifier.semantics {
                        contentDescription = clearCoverThumbnailsDescription
                    },
            )
        }

        AnimatedVisibility(visible = confirmingCoverClear) {
            // Scoped inside the AnimatedVisibility content, not hoisted above it: the strip is
            // fully removed from composition on close (default exit), so this state and effect are
            // naturally fresh on every open rather than needing an explicit reset.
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
                // snap() mirrors the reduced-motion branch elsewhere (e.g. PageTrackerTrack) —
                // the same call either way, differing only in whether it's animated. This is a
                // move (motion-grounding §0), so the animated branch is Motion.spatial rather than
                // a bespoke spring().
                scrollState.animateScrollTo(target, if (reducedMotion) snap() else Motion.spatial)
            }
            ConfirmClearCoverThumbnailsStrip(
                onCancel = { confirmingCoverClear = false },
                onConfirm = {
                    confirmingCoverClear = false
                    onClearCoverThumbnails()
                },
                modifier = Modifier.onGloballyPositioned { stripCoordinates = it },
            )
        }
    }
}

private fun StorageState.isClearable(): Boolean = this is StorageState.Ready && bytes > 0L

/**
 * Size and cost on **one** line — `148 MB · rebuilds as you read` — not a size line with a sentence
 * of prose stacked under it. Two rows of three lines each made the storage group the wordiest block
 * in the app's modals, in a surface whose whole complaint was that prose stands in for controls.
 *
 * [cost] is only appended to a real number: under `Calculating…` or `Couldn't read` there is nothing
 * for it to qualify, and "Couldn't read · rebuilds as you read" reads as a contradiction.
 */
@Composable
private fun StorageRow(
    label: String,
    cost: String,
    state: StorageState,
    modifier: Modifier = Modifier,
    trailingContent: @Composable () -> Unit,
) {
    val units =
        ByteUnitLabels(
            bytes = stringResource(R.string.settings_storage_unit_bytes),
            kilobytes = stringResource(R.string.settings_storage_unit_kilobytes),
            megabytes = stringResource(R.string.settings_storage_unit_megabytes),
            gigabytes = stringResource(R.string.settings_storage_unit_gigabytes),
        )
    val supportingText =
        when (state) {
            StorageState.Calculating -> stringResource(R.string.settings_storage_calculating)
            StorageState.Failed -> stringResource(R.string.settings_storage_failed)
            is StorageState.Ready ->
                stringResource(
                    R.string.settings_storage_size_and_cost,
                    // Isolated so the number stays welded to its unit under an RTL layout
                    // direction, instead of being flung to the far margin on its own (#46).
                    bidiIsolate(formatBytes(state.bytes, units)),
                    cost,
                )
        }

    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
                supportingColor = GlassMutedColor,
            ),
        headlineContent = { Text(label) },
        supportingContent = { Text(supportingText) },
        trailingContent = trailingContent,
        modifier = modifier,
    )
}

@Composable
private fun ConfirmClearCoverThumbnailsStrip(
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier.fillMaxWidth().padding(horizontal = Spacing.xl, vertical = Spacing.sm),
    ) {
        Text(
            text = stringResource(R.string.settings_storage_cover_thumbnails_confirm_body),
            style = MaterialTheme.typography.bodySmall,
            color = GlassMutedColor,
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.End,
        ) {
            YattaTextButton(
                text = stringResource(R.string.settings_storage_cover_thumbnails_cancel),
                onClick = onCancel,
                contentColor = GlassContentColor,
            )
            YattaTextButton(
                text = stringResource(R.string.settings_storage_cover_thumbnails_confirm_action),
                onClick = onConfirm,
                contentColor = GlassErrorColor,
            )
        }
    }
}
