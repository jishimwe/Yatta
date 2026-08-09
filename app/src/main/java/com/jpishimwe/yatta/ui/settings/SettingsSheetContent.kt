package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.ui.designsystem.GlassSegmentedControl
import com.jpishimwe.yatta.ui.designsystem.SheetControlRow
import com.jpishimwe.yatta.ui.designsystem.SheetGroupLabel
import com.jpishimwe.yatta.ui.designsystem.SheetToggleRow
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The settings sheet's groups — **three** sections (Storage · Reading · Appearance), each holding
 * rows that name themselves on their own line ([SheetControlRow] / [SheetToggleRow] / the storage
 * rows). Title language previously carried a fourth [SheetGroupLabel] of its own, which made a
 * caption for one control a structural peer of the real sections; it is a row under Reading now, and
 * moves to a Metadata group when Pass 3 adds the write-consent toggle beside it.
 *
 * [modifier] is expected to carry `Modifier.weight(1f, fill = false)`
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
        // A4: settingsLoaded flips exactly once, from the synthetic cold-start default to the
        // settled DataStore value. Keying on it forces this subtree to recompose fresh on that
        // flip, so the segmented controls' AnimatedVisibility composes straight at its target and
        // the Switch initialises at its value, instead of animating from the wrong default. Wraps
        // the children, not the scrolling Column above — keying the scroll container itself would
        // reset scroll position on the flip.
        key(uiState.settingsLoaded) {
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
            SheetControlRow(label = stringResource(R.string.settings_reading_direction)) {
                GlassSegmentedControl(
                    options = ReadingDirection.entries,
                    selectedOption = uiState.defaultReadingDirection,
                    onOptionSelected = { onEvent(SettingsEvent.SetDefaultReadingDirection(it)) },
                    groupName = stringResource(R.string.settings_reading_direction),
                    iconProvider = { directionIcon(it) },
                    labelProvider = { directionShortName(it) },
                    nameProvider = { directionName(it) },
                    selectedColor = MaterialTheme.colorScheme.primary,
                    onSelectedColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
            SheetControlRow(label = stringResource(R.string.settings_title_language)) {
                GlassSegmentedControl(
                    options =
                        listOf(TitleLanguage.English, TitleLanguage.Romaji, TitleLanguage.Native),
                    selectedOption = uiState.titleLanguage,
                    onOptionSelected = { onEvent(SettingsEvent.SetTitleLanguage(it)) },
                    groupName = stringResource(R.string.settings_title_language),
                    iconProvider = { titleLanguageIcon(it) },
                    labelProvider = { titleLanguageLabel(it) },
                    nameProvider = { titleLanguageLabel(it) },
                    selectedColor = MaterialTheme.colorScheme.primary,
                    onSelectedColor = MaterialTheme.colorScheme.onPrimary,
                )
            }

            SheetGroupLabel(
                title = stringResource(R.string.settings_section_appearance),
                modifier = Modifier.padding(top = Spacing.lg),
            )
            SheetToggleRow(
                label = stringResource(R.string.settings_reduce_motion_label),
                supporting =
                    stringResource(
                        if (uiState.reduceMotion) {
                            R.string.settings_reduce_motion_on
                        } else {
                            R.string.settings_reduce_motion_off
                        },
                    ),
                checked = uiState.reduceMotion,
                onCheckedChange = { onEvent(SettingsEvent.SetReduceMotion(it)) },
            )

            Spacer(Modifier.height(Spacing.sm))
        }
    }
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
                        settingsLoaded = true,
                    ),
                onEvent = {},
            )
        }
    }
}
