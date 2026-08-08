package com.jpishimwe.yatta.ui.settings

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
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton

/**
 * The settings sheet's storage group (settings-truth-plan A2/D2): two independently sized, cleared
 * rows rather than one number averaging a cheap store and an expensive one. Cover thumbnails is the
 * one that costs a re-extract across the whole library, so it alone gets an inline confirm strip
 * (the `ManageLibrariesSheet` precedent, D2) — clearing the page cache is a free recovery tool that
 * wants no gate in front of it. No meter, no budget denominator (D3): each row just states its size
 * and its cost in one line.
 *
 * Coil's own disk cache (fetched MangaDex art) is deliberately left out — small enough not to
 * warrant a third row.
 */
@Composable
fun SettingsStorageSection(
    pageCacheState: StorageState,
    coverThumbnailState: StorageState,
    onClearPageCache: () -> Unit,
    onClearCoverThumbnails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmingCoverClear by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        StorageRow(
            label = stringResource(R.string.settings_storage_page_cache_label),
            costLine = stringResource(R.string.settings_storage_page_cache_cost),
            state = pageCacheState,
        ) {
            // C4/N1: nothing else evicts a comic's page cache, so this is the app's one recovery
            // tool for stale pages — it wants a tonal button's weight, and no confirm gate in front
            // of it (unlike the cover-thumbnail row below, which is expensive to undo).
            YattaTonalButton(
                text = stringResource(R.string.settings_storage_clear),
                onClick = onClearPageCache,
                enabled = pageCacheState.isClearable(),
            )
        }

        StorageRow(
            label = stringResource(R.string.settings_storage_cover_thumbnails_label),
            costLine = stringResource(R.string.settings_storage_cover_thumbnails_cost),
            state = coverThumbnailState,
        ) {
            YattaTextButton(
                text = stringResource(R.string.settings_storage_clear),
                onClick = { confirmingCoverClear = true },
                enabled = coverThumbnailState.isClearable(),
            )
        }

        AnimatedVisibility(visible = confirmingCoverClear) {
            ConfirmClearCoverThumbnailsStrip(
                onCancel = { confirmingCoverClear = false },
                onConfirm = {
                    confirmingCoverClear = false
                    onClearCoverThumbnails()
                },
            )
        }
    }
}

private fun StorageState.isClearable(): Boolean = this is StorageState.Ready && bytes > 0L

@Composable
private fun StorageRow(
    label: String,
    costLine: String,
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
    val sizeText =
        when (state) {
            StorageState.Calculating -> stringResource(R.string.settings_storage_calculating)
            is StorageState.Ready -> formatBytes(state.bytes, units)
            StorageState.Failed -> stringResource(R.string.settings_storage_failed)
        }

    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
                supportingColor = GlassMutedColor,
            ),
        headlineContent = { Text(label) },
        supportingContent = {
            Column {
                Text(sizeText)
                Text(costLine, style = MaterialTheme.typography.bodySmall)
            }
        },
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
