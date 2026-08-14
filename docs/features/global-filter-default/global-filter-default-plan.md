---
type: plan
feature: global-filter-default
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/global-filter-default
---

# Global Page-Filter Default - Plan

## Task board

- [x] `FilterSettingsStore.globalDefault: Flow<PageFilterSpec>` + `resolveGlobalSpec` internal fn
- [x] `SettingsViewModel` wiring: inject the store, 4-way `combine`, `globalFilterDefault` field,
      `ResetGlobalFilterDefault` event
- [x] `pageFilterDefaultSummary` formatter (`ui/settings`)
- [x] `SettingsSheetContent.kt` Reading-section row
- [x] Strings
- [x] `FilterSettingsStoreTest` + `SettingsViewModelTest` coverage
- [x] `SettingsSheetContentTest` (androidTest) coverage for the new row

## Context

Issue #33 (settings audit Pass 3, D3): `FilterSettingsStore` resolves per-comic → global →
`PageFilterSpec.None`, and the only existing write path into the global scope is the reader's
"Use for all comics" button (`ReaderEvent.SaveFilterAsDefault`, `PageFilterSection.kt`). Nothing
in Settings shows what that global default currently *is*, and there is no way to clear it short
of reopening a comic, dialing every slider back to neutral, and tapping "Use for all comics"
again.

The issue is explicit that this must **not** become a second filter editor — a picker here would
let the Settings sheet and the reader's filter panel disagree about the same stored value. The fix
is read-only: state the current global default in one line, and offer a Reset that clears it back
to `PageFilterSpec.None` — the exact write `SaveFilterAsDefault` already makes when the on-screen
spec happens to be identity.

Placement is already decided in-repo, not just in the audit: `settings-language-plan.md:265-267`
keeps the Reading section's `SheetGroupLabel` alive specifically because it expects "the section
growing (D3's global-filters row, Pass 3)" — this row lands under **Reading**, beside reading
direction and title language, not a new group.

## Scope

**Included:**
- `FilterSettingsStore` gains a `Flow<PageFilterSpec>` that reflects the global scope alone
  (mirrors `AppSettingsStore.settings`'s live-Flow idiom; today `FilterSettingsStore` only exposes
  one-shot `suspend fun load(comicId)`, which resolves *through* the per-comic override and can't
  be read for "global alone").
- A read-only row in the Settings sheet's Reading section: a one-line summary of the global
  default's active fields, plus a "Reset" button that writes `PageFilterSpec.None` to the global
  scope.
- Reset is disabled when the global default is already `PageFilterSpec.None` (mirrors
  `SettingsStorageSection`'s `StorageState.isClearable()` gate on its own Clear buttons).

**Excluded:**
- Any slider, toggle, or other authoring control for the global default in Settings — the issue's
  entire point is that this stays read-only. Per-comic and global filters are still authored
  exclusively from the reader's filter panel.
- Any change to `FilterSettingsStore`'s per-comic-over-global resolution (`resolveFilterSpec`) or
  to `ReaderEvent.SaveFilterAsDefault`/`ResetFilter` — both already correct and untouched.
- A confirmation dialog on Reset — unlike #32's reader-direction promotion (which needed one
  because a long-press is otherwise invisible), this is an explicit labeled button next to the
  value it affects, the same weight as the Storage section's un-confirmed "Clear" (page cache).
  Only the cover-thumbnail Clear in that section gates behind a confirm strip, because *that*
  clear is expensive to undo (a full re-extract); resetting a filter default is not.

## Approach

**Store:** add `internal fun resolveGlobalSpec(prefs: Preferences): PageFilterSpec =
specFor(prefs, GLOBAL_SCOPE) ?: PageFilterSpec.None` beside the existing `resolveFilterSpec`/
`specFor` (same testable-without-DataStore shape), then `val globalDefault: Flow<PageFilterSpec> =
dataStore.data.catch { ... }.map(::resolveGlobalSpec)` on `FilterSettingsStore`, reusing the same
`catch` behavior `load()` already has (IOException → `emptyPreferences()`). No new write method:
Reset calls the existing `save(comicId = null, PageFilterSpec.None)` — the same call
`ReaderViewModel.saveFilterAsDefault()` makes when the on-screen spec is already identity.

**ViewModel:** `SettingsViewModel` takes `FilterSettingsStore` as a fourth constructor param and a
fourth `combine()` input. The file's own comment ("Three flows, not five — stays inside
kotlinx.coroutines' typed combine overloads") needs updating to say four, not three — `combine`
has a typed 4-flow overload, so this stays inside the same constraint, just one flow closer to it.
`SettingsUiState` gains `globalFilterDefault: PageFilterSpec = PageFilterSpec.None`; `SettingsEvent`
gains `data object ResetGlobalFilterDefault`, handled with `viewModelScope.launch {
filterSettingsStore.save(null, PageFilterSpec.None) }` — the same one-line shape as
`SetReduceMotion`.

**Formatter:** new `pageFilterDefaultSummary(spec: PageFilterSpec): String` in
`ui/settings/SettingsFilterSummary.kt`, `@Composable` (matches `SettingsDisplayNames.kt`'s
`stringResource`-per-branch idiom, not `SeriesFacts.kt`'s Compose-free split — there's no existing
caller that needs this off the UI thread). Reuses the *existing* `filter_grayscale`/`filter_sepia`/
`filter_brightness`/`filter_contrast`/`filter_saturation`/`filter_denoise`/`filter_sharpen`/
`filter_auto_crop` strings (`PageFilterSection.kt` already spends these on the same eight fields)
and `ui.reader.filterValueLabel` (`PageFilterFormat.kt`, already public and pure) for the numeric
readouts, so the settings summary and the reader's own slider readouts can never drift into two
different vocabularies for the same field. `PageFilterSpec.None` short-circuits to a dedicated
"no adjustments" string. Otherwise: one entry per active field (booleans just add their label;
brightness/contrast/saturation/denoise add `"<label> <filterValueLabel(...)>"`), joined with `", "`
— the same literal separator `ComicDetail.kt`'s genre join and `MetadataApplier.kt`'s genre join
already use for a flat field list (not `" · "`, which this codebase reserves for joining
independent facts like `publisher · year`, not variations on one setting).

**Row:** `SheetInfoRow(label = ..., supporting = pageFilterDefaultSummary(...), trailingContent =
{ YattaTonalButton("Reset", enabled = spec != PageFilterSpec.None, onClick = { onEvent(...) }) })`
in `SettingsSheetContent.kt`'s Reading section, after the title-language `SheetControlRow` and
before the Appearance `SheetGroupLabel`. Wrapped in `key(uiState.settingsLoaded)` like the two
segmented controls and the reduce-motion toggle above it in the same section — A4 applies here too:
the synthetic cold-start default (`PageFilterSpec.None`, disabled Reset) flips to the real settled
value in the same recomposition that `settingsLoaded` flips, and `YattaTonalButton` animates its
own enabled/disabled color, so this needs the same treatment those three rows already got rather
than a fourth different cold-start flash to chase down later. The About section's `SheetInfoRow`s
stay unkeyed on purpose (their values are compile-time constants, per that file's own comment) —
this new row is not in that category.

## Tasks

1. **`FilterSettingsStore.kt`**: add `resolveGlobalSpec` (internal, beside `resolveFilterSpec`) and
   `globalDefault: Flow<PageFilterSpec>` (constructor-scope `val`, same `catch` as `load`).
2. **`SettingsViewModel.kt`**: add `filterSettingsStore: FilterSettingsStore` constructor param;
   extend `combine()` to 4 flows and update its "three flows, not five" comment; add
   `globalFilterDefault` to `SettingsUiState`; add `SettingsEvent.ResetGlobalFilterDefault`
   (KDoc mirrors `ClearPageCache`'s, citing #33) and its `onEvent` branch.
3. **`ui/settings/SettingsFilterSummary.kt`** (new file): `pageFilterDefaultSummary(spec)` per
   Approach above.
4. **Strings** (`strings.xml`, beside `settings_reading_direction`/`settings_title_language`):
   `settings_filter_default_label` ("Default page filters"), `settings_filter_default_none` ("No
   adjustments"), `settings_filter_default_reset` ("Reset").
5. **`SettingsSheetContent.kt`**: the new row per Approach, plus the `SheetInfoRow`/
   `YattaTonalButton` imports it needs.
6. **Tests**:
   - `FilterSettingsStoreTest.kt`: `resolveGlobalSpec` returns `None` when unset and returns the
     saved spec when set (pure, in-memory `Preferences`, mirrors the existing `resolveFilterSpec`
     cases); a `globalDefault` flow test analogous to the existing `save`/`load` cases, asserting it
     reflects the global scope and is unaffected by a per-comic `save`.
   - `SettingsViewModelTest.kt`: add a mocked `FilterSettingsStore` to the harness's `viewModel()`
     builder (`coEvery`-style, matching `appSettingsStore`'s treatment); a test that `uiState`
     surfaces a saved global spec; a test that `ResetGlobalFilterDefault` calls `save(null,
     PageFilterSpec.None)` (`coVerify`).
   - `SettingsSheetContentTest.kt` (androidTest): the new row renders the summary for a non-`None`
     global default and shows "No adjustments" for `None`; Reset is disabled when the default is
     already `None`.

## Verification

- `ktlintFormat` / `ktlintCheck` clean
- `assembleDebug` succeeds after each task
- `test` passes, including the new `FilterSettingsStoreTest`/`SettingsViewModelTest` cases
- Manual: set a few filter sliders in the reader, tap "Use for all comics", open Settings → Reading
  and confirm the row states the same adjustments; tap Reset; confirm the row now reads "No
  adjustments" and Reset is disabled; open a comic with no per-comic override and confirm it no
  longer applies the old default.
