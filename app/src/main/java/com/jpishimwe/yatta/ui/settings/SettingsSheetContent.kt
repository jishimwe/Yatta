package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.GlassSegmentedControl
import com.jpishimwe.yatta.ui.designsystem.SheetControlRow
import com.jpishimwe.yatta.ui.designsystem.SheetGroupLabel
import com.jpishimwe.yatta.ui.designsystem.SheetInfoRow
import com.jpishimwe.yatta.ui.designsystem.SheetToggleRow
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.reader.readerModeIcon
import com.jpishimwe.yatta.ui.reader.readerModeName
import com.jpishimwe.yatta.ui.reader.readerModeShortName
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The settings sheet's groups — **six** sections (Library · Storage · Reading · Metadata ·
 * Appearance · About), each holding rows that name themselves on their own line
 * ([SheetControlRow] / [SheetToggleRow] / [SheetInfoRow] / the storage rows). Title language
 * previously carried a fourth [SheetGroupLabel] of its own, which made a caption for one control a
 * structural peer of the real sections; then it was a row under Reading; now (#35) it shares a
 * Metadata group with the write-consent toggle, since both are "how Yatta treats your metadata."
 * Library (Pass 3, #34) folded in the standalone `ManageLibrariesSheet` — a relocation, not a
 * rebuild, since every root's stats/health/actions already existed there.
 *
 * [modifier] is expected to carry `Modifier.weight(1f, fill = false)`
 * from the caller's `ColumnScope` (D1/D7) — this composable's own root `Column` is the one that
 * scrolls, so a tall sheet at large font scale reaches every group instead of being clipped to
 * `AnchoredGlassSheet`'s 70% cap. See that file's KDoc for why an unconditional `verticalScroll`
 * wrapper elsewhere would be wrong: this one is conditional on the caller supplying the weight.
 *
 * [libraries]/[libraryStats]/[libraryHealth]/[relinkError] back the Library group the same way
 * [SettingsStorageSection]'s state does the Storage group below it — plain external parameters
 * with no `SettingsViewModel` involvement, since library state/actions stay owned by
 * `LibraryViewModel` (see [SettingsSheet]'s own KDoc). All default so every pre-existing call site
 * and test keeps compiling unchanged.
 */
@Composable
fun SettingsSheetContent(
    uiState: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    libraries: List<Library> = emptyList(),
    libraryStats: Map<Long, LibraryStats> = emptyMap(),
    libraryHealth: Map<Long, LibraryHealth> = emptyMap(),
    relinkError: String? = null,
) {
    val scrollState = rememberScrollState()
    // #21: the confirm strip needs to scroll itself into view against this exact viewport — the
    // scrollable Column's own coordinates, captured once it's laid out — not the raw window, so the
    // math holds even while AnchoredGlassSheet is mid-morph (it scales/translates its content).
    var scrollContainerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // #26: settings has no cover to seed from, so the segmented controls below run the fixed brand
    // accent through the same clampSeedFill/onSeedColor pipeline every cover-seeded control uses,
    // rather than reading `colorScheme.primary`/`onPrimary` directly — the exception is *where* the
    // seed comes from, not whether it goes through the seed pipeline (design-language §2).
    val seedFill = clampSeedFill(MaterialTheme.colorScheme.primary)
    val onSeedFill = onSeedColor(seedFill)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .onGloballyPositioned { scrollContainerCoordinates = it }
                .verticalScroll(scrollState),
    ) {
        SheetGroupLabel(stringResource(R.string.settings_section_library))
        SettingsLibrarySection(
            libraries = libraries,
            libraryStats = libraryStats,
            libraryHealth = libraryHealth,
            relinkError = relinkError,
            onRescanLibrary = { onEvent(SettingsEvent.RescanLibrary(it)) },
            onRescanAllLibraries = { onEvent(SettingsEvent.RescanAllLibraries) },
            onRelinkLibrary = { onEvent(SettingsEvent.RelinkLibrary(it)) },
            onRemoveLibrary = { onEvent(SettingsEvent.RemoveLibrary(it)) },
            onAddLibraryRoot = { onEvent(SettingsEvent.AddLibraryRoot) },
            scrollState = scrollState,
            scrollContainerCoordinates = scrollContainerCoordinates,
        )

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_storage),
            modifier = Modifier.padding(top = Spacing.lg),
        )
        // Deliberately outside any key() below — see the two comments further down. This section
        // owns `confirmingCoverClear` remember state (#20) that must survive the settingsLoaded
        // flip, not be silently reset by it.
        SettingsStorageSection(
            pageCacheState = uiState.pageCacheState,
            coverThumbnailState = uiState.coverThumbnailState,
            onClearPageCache = { onEvent(SettingsEvent.ClearPageCache) },
            onClearCoverThumbnails = { onEvent(SettingsEvent.ClearCoverThumbnails) },
            scrollState = scrollState,
            scrollContainerCoordinates = scrollContainerCoordinates,
        )

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_reading),
            modifier = Modifier.padding(top = Spacing.lg),
        )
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

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_metadata),
            modifier = Modifier.padding(top = Spacing.lg),
        )
        SheetControlRow(label = stringResource(R.string.settings_title_language)) {
            key(uiState.settingsLoaded) {
                GlassSegmentedControl(
                    options =
                        listOf(TitleLanguage.English, TitleLanguage.Romaji, TitleLanguage.Native),
                    selectedOption = uiState.titleLanguage,
                    onOptionSelected = { onEvent(SettingsEvent.SetTitleLanguage(it)) },
                    groupName = stringResource(R.string.settings_title_language),
                    iconProvider = { titleLanguageIcon(it) },
                    labelProvider = { titleLanguageLabel(it) },
                    nameProvider = { titleLanguageLabel(it) },
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
            }
        }
        // #35: the consent gate every MetadataWriter call passes through (GatingMetadataWriter) —
        // same cold-start-flash treatment as Reduce motion below.
        key(uiState.settingsLoaded) {
            SheetToggleRow(
                label = stringResource(R.string.settings_write_metadata_label),
                supporting =
                    stringResource(
                        if (uiState.writeMetadataToFiles) {
                            R.string.settings_write_metadata_on
                        } else {
                            R.string.settings_write_metadata_off
                        },
                    ),
                checked = uiState.writeMetadataToFiles,
                onCheckedChange = { onEvent(SettingsEvent.SetWriteMetadataToFiles(it)) },
            )
        }

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_appearance),
            modifier = Modifier.padding(top = Spacing.lg),
        )
        // Same reasoning as the segmented controls above: the Switch is stock Material3 with no
        // "don't animate this transition" parameter of its own, so keying it is the only way to
        // stop it initialising with a thumb-slide from the synthetic default (#20).
        key(uiState.settingsLoaded) {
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
        }

        SheetGroupLabel(
            title = stringResource(R.string.settings_section_about),
            modifier = Modifier.padding(top = Spacing.lg),
        )
        // No key(uiState.settingsLoaded) wrapper here — unlike the Reading/Appearance controls
        // above, this group has no cold-start default-vs-settled animation to suppress: its values
        // are compile-time constants, constant from the first frame.
        SheetInfoRow(
            label = stringResource(R.string.settings_about_version_label),
            supporting =
                stringResource(
                    R.string.settings_about_version_value,
                    uiState.versionName,
                    uiState.versionCode,
                    uiState.buildType,
                    uiState.gitSha,
                ),
        )
        SheetInfoRow(
            label = stringResource(R.string.settings_about_licenses_label),
            onClick = { onEvent(SettingsEvent.OpenLicenses) },
            trailingContent = {
                Icon(YattaIcons.CaretRight, contentDescription = null, tint = GlassMutedColor)
            },
        )
        // crash-visibility-plan task 9: a row under the existing About group, not its own section —
        // SettingsSheetContentTest hard-asserts exactly six section headings.
        SheetInfoRow(
            label = stringResource(R.string.settings_about_diagnostics_label),
            onClick = { onEvent(SettingsEvent.OpenCrashLogs) },
            trailingContent = {
                Icon(YattaIcons.CaretRight, contentDescription = null, tint = GlassMutedColor)
            },
        )

        Spacer(Modifier.height(Spacing.sm))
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
                        writeMetadataToFiles = true,
                        pageCacheState = StorageState.Ready(155_190_723L),
                        coverThumbnailState = StorageState.Ready(64_190_723L),
                        globalFilterDefault = PageFilterSpec(brightness = 0.15f, sharpen = true),
                        settingsLoaded = true,
                        // Golden-stability discipline (settings-about-plan Approach): explicit
                        // literals, never the live BuildConfig defaults, so this preview's
                        // auto-generated Roborazzi golden doesn't churn on every commit's git SHA.
                        versionName = "1.0.6",
                        versionCode = 142,
                        buildType = "release",
                        gitSha = "a1b2c3d4",
                    ),
                onEvent = {},
            )
        }
    }
}
