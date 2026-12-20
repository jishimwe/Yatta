package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassSegmentedControl
import com.jpishimwe.yatta.ui.designsystem.SheetControlRow
import com.jpishimwe.yatta.ui.designsystem.SheetInfoRow
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.reader.readerModeIcon
import com.jpishimwe.yatta.ui.reader.readerModeName
import com.jpishimwe.yatta.ui.reader.readerModeShortName

/**
 * The settings sheet's Reading group — default reading direction, default reading mode (#36), and
 * the global page-filter default with its Reset action. Split out of [SettingsSheetContent] to
 * keep that file under the line cap; same "plain external parameters, no `SettingsViewModel`
 * involvement" shape as [SettingsStorageSection]. [seedFill]/[onSeedFill] are threaded down rather
 * than recomputed here — [SettingsSheetContent] runs the fixed brand accent through
 * `clampSeedFill`/`onSeedColor` once for every cover-seeded control on the sheet.
 */
@Composable
fun SettingsReadingSection(
    uiState: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    seedFill: Color,
    onSeedFill: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SheetControlRow(label = stringResource(R.string.settings_reading_direction)) {
            // A4/#20: settingsLoaded flips exactly once, from the synthetic cold-start default to
            // the settled DataStore value, in the same recomposition that replaces the default
            // selection with the real one — so a boolean threaded into the control's own enter/exit
            // transitions would still animate (the flag and the value land together). Keying this
            // one stateless leaf discards its AnimatedVisibility's Transition on that flip and
            // rebuilds it already settled at the new selection, with no animation to suppress.
            // Scoped to just this control, not the subtree, so nothing outside it — in particular
            // SettingsStorageSection's confirmingCoverClear above — is reset by the same flip.
            key(uiState.settingsLoaded) {
                GlassSegmentedControl(
                    options = ReadingDirection.entries,
                    selectedOption = uiState.defaultReadingDirection,
                    onOptionSelected = { onEvent(SettingsEvent.SetDefaultReadingDirection(it)) },
                    groupName = stringResource(R.string.settings_reading_direction),
                    iconProvider = { directionIcon(it) },
                    labelProvider = { directionShortName(it) },
                    nameProvider = { directionName(it) },
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
            }
        }
        // #36: the app default ReaderViewModel.open() falls back to for a never-before-opened comic
        // — same GlassSegmentedControl call shape ReaderDisplayPanelContent already uses for the
        // per-comic picker (settings-audit-2026-08-08 P1).
        SheetControlRow(label = stringResource(R.string.settings_reading_mode)) {
            key(uiState.settingsLoaded) {
                GlassSegmentedControl(
                    options = ReadingMode.entries,
                    selectedOption = uiState.defaultReadingMode,
                    onOptionSelected = { onEvent(SettingsEvent.SetDefaultReadingMode(it)) },
                    groupName = stringResource(R.string.settings_reading_mode),
                    iconProvider = { readerModeIcon(it) },
                    labelProvider = { readerModeShortName(it) },
                    nameProvider = { readerModeName(it) },
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
            }
        }
        // A4/#20 applies here too: the synthetic cold-start default (PageFilterSpec.None, disabled
        // Reset) flips to the real settled value in the same recomposition settingsLoaded flips, and
        // YattaTonalButton animates its own enabled/disabled color — same treatment as the two
        // segmented controls above, so this doesn't need a fourth cold-start flash chased down later.
        key(uiState.settingsLoaded) {
            SheetInfoRow(
                label = stringResource(R.string.settings_filter_default_label),
                supporting = pageFilterDefaultSummary(uiState.globalFilterDefault),
                trailingContent = {
                    YattaTonalButton(
                        text = stringResource(R.string.settings_filter_default_reset),
                        onClick = { onEvent(SettingsEvent.ResetGlobalFilterDefault) },
                        enabled = uiState.globalFilterDefault != PageFilterSpec.None,
                    )
                },
            )
        }
    }
}
