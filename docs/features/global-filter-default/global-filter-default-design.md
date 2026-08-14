---
type: design
feature: global-filter-default
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/global-filter-default
---

# Global Page-Filter Default - Design

## Overview

Settings → Reading gained a fourth row, below Title language: a read-only line stating the reader's
current **global** page-filter default (the value `FilterSettingsStore` falls back to when a comic
has no per-comic override), plus a "Reset" button that clears it back to `PageFilterSpec.None`. No
picker, slider, or toggle was added — the row only ever mirrors what the reader's own filter panel
last wrote via "Use for all comics" (`ReaderEvent.SaveFilterAsDefault`); Settings still has no way
to author a filter. Closes #33.

## What was built

- `data/FilterSettingsStore.kt` — `internal fun resolveGlobalSpec(prefs)` (global scope alone, no
  per-comic fall-through) beside the existing `resolveFilterSpec`, and a new `val globalDefault:
  Flow<PageFilterSpec>` mapped off `dataStore.data` with the same `IOException` → `emptyPreferences()`
  catch `load()` already has. No new write method — Reset reuses the existing `save(comicId = null,
  PageFilterSpec.None)`.
- `ui/settings/SettingsViewModel.kt` — `FilterSettingsStore` is now a fourth constructor param; the
  `uiState` `combine()` grew from 3 flows to 4 (`filterSettingsStore.globalDefault` joins
  `appSettingsStore.settings`/`pageCacheSizeFlow()`/`coverThumbnailSizeFlow()`), still inside
  `kotlinx.coroutines.flow.combine`'s typed 4-flow overload. `SettingsUiState.globalFilterDefault`
  and `SettingsEvent.ResetGlobalFilterDefault` (→ `filterSettingsStore.save(null,
  PageFilterSpec.None)`) round out the wiring.
- `ui/settings/SettingsFilterSummary.kt` (new) — `pageFilterDefaultSummary(spec)`: `PageFilterSpec.
  None` short-circuits to "No adjustments"; otherwise one entry per active field (grayscale, sepia,
  brightness, contrast, saturation, denoise, sharpen, autoCrop, in that order), joined with `", "`.
  Reuses the reader filter panel's own `filter_*` label strings and `ui.reader.filterValueLabel`
  (`PageFilterFormat.kt`) for the numeric readouts — the settings summary and the panel's slider
  readouts share one vocabulary by construction, not by convention.
- `ui/settings/SettingsSheetContent.kt` — the new row, `SheetInfoRow` + a `YattaTonalButton` Reset
  (`enabled = globalFilterDefault != PageFilterSpec.None`), wrapped in the same
  `key(uiState.settingsLoaded)` cold-start-flash guard the reading-direction/title-language
  segmented controls and reduce-motion toggle above it already use. `SettingsSheetContentPreview`'s
  fixture state now carries a non-`None` `globalFilterDefault` so the row renders with content.
- Strings: `settings_filter_default_label` ("Default page filters"), `settings_filter_default_none`
  ("No adjustments"), `settings_filter_default_reset` ("Reset").
- Tests: `FilterSettingsStoreTest` (`resolveGlobalSpec` unset/set cases, plus `globalDefault` flow
  cases proving it reflects a global save and ignores a per-comic one); `SettingsViewModelTest`
  (`uiState` surfaces a mocked `filterSettingsStore.globalDefault`; `ResetGlobalFilterDefault`
  `coVerify`s the `save(null, PageFilterSpec.None)` call); `SettingsSheetContentTest` (androidTest —
  the row's "No adjustments" / active-fields text, Reset's enabled state, and that tapping Reset
  emits the event).

## Design decisions

- **Read-only by construction, not by convention.** The issue's whole complaint was the risk of a
  second filter editor disagreeing with the reader's panel. There is no field in this row that
  writes anything except the one all-or-nothing Reset button — no slider, no per-field control — so
  there's no code path here that *could* diverge from what `SaveFilterAsDefault` last wrote.
- **`FilterSettingsStore` needed a live `Flow`, not a second `suspend fun`.** The existing `load(
  comicId)` always resolves *through* the per-comic scope first; there's no way to ask it for "the
  global scope alone." `globalDefault` mirrors `AppSettingsStore.settings`'s Flow-off-`dataStore.data`
  shape instead of a one-shot read, so the row updates live if the global default changes while
  Settings is open (e.g. an instrumented test toggles it, or — in principle — a second window).
- **No new write method.** Reset's `filterSettingsStore.save(null, PageFilterSpec.None)` is
  byte-for-byte the same call `ReaderViewModel.saveFilterAsDefault()` already makes when the
  on-screen spec happens to be identity. Adding a `resetGlobal()` wrapper around a single existing
  call would have been an abstraction with one caller.
- **No confirmation dialog on Reset**, unlike #32's reader-direction "use for all comics" promotion
  (which needed one because a long-press gesture is otherwise invisible). This Reset is an explicit,
  already-labeled button sitting directly beside the value it clears — the same weight as the
  Storage section's un-confirmed page-cache Clear. Only that section's cover-thumbnail Clear gates
  behind a confirm strip, because that clear is expensive to undo (a full re-extract across the
  library); resetting a filter default costs nothing to redo from the reader.
- **`key(uiState.settingsLoaded)` wrap, matching the section's existing A4 treatment.** The synthetic
  cold-start default (`PageFilterSpec.None`, disabled Reset) flips to the real settled value in the
  same recomposition `settingsLoaded` flips, and `YattaTonalButton` animates its own enabled/disabled
  color — the same class of cold-start flash the two segmented controls and the reduce-motion toggle
  in this section were already keyed to suppress. The About section's `SheetInfoRow`s stay unkeyed
  because their values are compile-time constants; this row isn't in that category.
- **Vocabulary reuse over a second formatter.** `pageFilterDefaultSummary` calls the exact same
  `filter_*` string resources and `filterValueLabel` the reader's own `PageFilterSection` uses for
  its slider readouts, rather than writing a parallel set of "settings-flavored" labels or a second
  percent formatter. A future change to how a filter value is worded or rounded only has one place
  to happen.

## Known gaps

- **Not device-verified.** All coverage here is unit-test and Robolectric/instrumented-compile
  level; nobody has opened Settings → Reading on a real device or emulator, set filters in the
  reader, tapped "Use for all comics," and confirmed the row and Reset button read and behave
  correctly on-screen.
- **Roborazzi goldens not yet recorded** (no separate issue — the standing `record-goldens.yml`
  process CLAUDE.md documents for every visual change, not a defect specific to this feature). This
  change adds a new row to `SettingsSheetGoldenTest.phone`/`.tabletLandscape` and
  `SettingsSheetContentPreview`'s rendered output; `verifyRoborazzi` will fail in CI against the old
  goldens until a human dispatches `record-goldens.yml`.
