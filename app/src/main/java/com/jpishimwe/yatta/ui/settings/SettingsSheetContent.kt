package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.SheetGroupLabel
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaSlidingPillToggle
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The settings sheet's groups. [modifier] is expected to carry `Modifier.weight(1f, fill = false)`
 * from the caller's `ColumnScope` (D1/D7) — this composable's own root `Column` is the one that
 * scrolls, so a tall sheet at large font scale reaches every group instead of being clipped to
 * `AnchoredGlassSheet`'s 70% cap. See that file's KDoc for why an unconditional `verticalScroll`
 * wrapper elsewhere would be wrong: this one is conditional on the caller supplying the weight.
 */
@Composable
fun SettingsSheetContent(
    uiState: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
    ) {
        SheetGroupLabel(stringResource(R.string.settings_section_storage))
        SettingsStorageSection(
            pageCacheState = uiState.pageCacheState,
            coverThumbnailState = uiState.coverThumbnailState,
            onClearPageCache = { onEvent(SettingsEvent.ClearPageCache) },
            onClearCoverThumbnails = { onEvent(SettingsEvent.ClearCoverThumbnails) },
        )

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_reading),
            modifier = Modifier.padding(top = Spacing.lg),
        )
        YattaSlidingPillToggle(
            options = listOf(ReadingDirection.Ltr, ReadingDirection.Rtl),
            selectedOption = uiState.defaultReadingDirection,
            onOptionSelected = { onEvent(SettingsEvent.SetDefaultReadingDirection(it)) },
            // Transitional — this call site is replaced by a GlassSegmentedControl (task 2), which
            // carries its own "Reading direction" string.
            groupName = stringResource(R.string.settings_section_reading),
            labelProvider = {
                stringResource(
                    if (it == ReadingDirection.Ltr) {
                        R.string.reader_direction_ltr
                    } else {
                        R.string.reader_direction_rtl
                    },
                )
            },
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )

        SheetGroupLabel(
            title = "Title Language",
            modifier = Modifier.padding(top = Spacing.lg),
        )
        YattaSlidingPillToggle(
            options = listOf(TitleLanguage.English, TitleLanguage.Romaji, TitleLanguage.Native),
            selectedOption = uiState.titleLanguage,
            onOptionSelected = { onEvent(SettingsEvent.SetTitleLanguage(it)) },
            // Transitional — this call site is replaced by a GlassSegmentedControl with real
            // strings (task 3); matches the group label above it, hardcoded there too until then.
            groupName = "Title Language",
            labelProvider = { it.name },
            modifier = Modifier.padding(horizontal = Spacing.lg),
        )

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_appearance),
            modifier = Modifier.padding(top = Spacing.lg),
        )
        ReduceMotionRow(
            enabled = uiState.reduceMotion,
            onToggle = { onEvent(SettingsEvent.SetReduceMotion(it)) },
        )

        Spacer(Modifier.height(Spacing.sm))
    }
}

@Composable
private fun ReduceMotionRow(
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ListItem(
        colors =
            ListItemDefaults.colors(
                containerColor = Color.Transparent,
                headlineColor = GlassContentColor,
                supportingColor = GlassMutedColor,
            ),
        headlineContent = { Text(stringResource(R.string.settings_reduce_motion_label)) },
        supportingContent = {
            val subtitleRes =
                if (enabled) {
                    R.string.settings_reduce_motion_on
                } else {
                    R.string.settings_reduce_motion_off
                }
            Text(stringResource(subtitleRes))
        },
        trailingContent = {
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors =
                    SwitchDefaults.colors(
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
            )
        },
        modifier = modifier.clickable { onToggle(!enabled) },
    )
}

@Preview
@Composable
private fun SettingsSheetContentPreview() {
    YattaTheme {
        Surface(color = Color(0xFF1A1B1F)) {
            SettingsSheetContent(
                uiState =
                    SettingsUiState(
                        defaultReadingDirection = ReadingDirection.Ltr,
                        reduceMotion = true,
                        titleLanguage = TitleLanguage.English,
                        pageCacheState = StorageState.Ready(155_190_723L),
                        coverThumbnailState = StorageState.Ready(64_190_723L),
                    ),
                onEvent = {},
            )
        }
    }
}
