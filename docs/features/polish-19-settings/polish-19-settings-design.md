---
type: design
feature: polish-19-settings
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-19-settings
  - polish-backlog
---

# Settings surface — Design

## Overview

Shipped the plan's full MVP: an `AppSettingsStore` (Preferences DataStore) backing an app-wide
`AppSettings` model, theme-root wiring so a "Reduce motion" override reaches `YattaTheme`, a gear
entry point in the library top bar's resting cluster, and a `GlassSheet`-based settings surface with
three groups — Storage (clear caches with a live size readout), Reading (default LTR/RTL direction),
Appearance (reduce motion toggle). All four stages (0–3) landed together rather than as separate
passes, since the pieces are small and interdependent.

Built on `master` directly, per this repo's trunk-based workflow. Other work landed on the same
files concurrently during implementation (a `TitleLanguage` setting and a `seriesRenormalized` flag
were added to `AppSettings`/`AppSettingsStore`/`SettingsSheetContent` by another session mid-session)
— this doc covers only what this plan scoped; the concurrent additions are a different, unrelated
feature that happened to extend the same new scaffolding.

## What was built

- `model/AppSettings.kt`: `defaultReadingDirection` + `reduceMotion`, both with safe defaults.
- `data/AppSettingsStore.kt`: wraps an injected `DataStore<Preferences>` (not the
  `Context.preferencesDataStore` property-delegate `DataStoreComicSettingsStore` uses) — that
  delegate caches one instance per declaration site for the process lifetime, which made the
  `AppSettingsStore` round-trip unit test impossible to isolate across test methods. Corrupt/empty
  prefs fall back to `AppSettings()` defaults via `.catch { IOException -> emit(emptyPreferences()) }`.
- `di/AppSettingsModule.kt`: provides the `DataStore<Preferences>` via `PreferenceDataStoreFactory`,
  the one piece of DI plumbing the constructor-injected-singleton design still needed.
- `ui/designsystem/LocalReducedMotion.kt`: added pure `effectiveReducedMotion(system, override)` —
  `system || (override ?: false)`, unit-tested as a truth table.
- `ui/theme/Theme.kt`: `YattaTheme` gained a `reduceMotionOverride: Boolean? = null` param feeding
  `effectiveReducedMotion`.
- `ui/YattaApp.kt` (new) + slimmed `MainActivity.kt`: the composition root now collects
  `AppSettingsViewModel`'s `AppSettings` above `YattaTheme`, so the reduce-motion override is live
  before the first screen composes.
- `ui/settings/AppSettingsViewModel.kt`: minimal Activity-scoped root VM — deliberately separate from
  `SettingsViewModel`, which also owns the two decode caches' disk-scanning size read and has no
  reason to live for the app's whole lifetime.
- `ui/settings/SettingsViewModel.kt` / `SettingsSheet.kt` / `SettingsSheetContent.kt`: the sheet
  itself — `SettingsViewModel` combines `AppSettingsStore.settings` with a separately-refreshed
  `storageBytes` `StateFlow`; `SettingsSheetContent` is the pure/testable half.
- `ui/settings/SettingsFormat.kt`: pure `formatBytes(Long): String` (`0 B` / `488 KB` / `148 MB` /
  `2.3 GB`), unit-tested at the boundaries.
- `ui/designsystem/YattaIcons.kt` + `res/drawable/ph_gear.xml`: vendored Phosphor's `gear` glyph
  (pinned commit, same process as the other 27 icons).
- `ui/library/LibraryTopBar.kt`: `RestingCluster` gained a gear `FloatingGlassCircle` after Rescan,
  before the Add FAB — always rendered (unlike Manage Libraries, settings doesn't depend on a loaded
  library).
- `ui/library/LibraryScreenContent.kt`: `settingsOpen`/`settingsAnchor` state + `SettingsSheet` host,
  mirroring `ManageLibrariesSheet`'s existing pattern exactly (entirely local to this composable, no
  new param threaded through `LibraryScreen`).
- `ui/reader/ReaderViewModel.kt`: the `?: ReadingDirection.Ltr` fallback in `open()` now reads
  `appSettingsStore.settings.first().defaultReadingDirection` when no per-comic direction is saved —
  a per-comic saved direction still wins, exactly as the plan specified.
- `strings.xml`: new `settings_*` entries; the direction pill reuses the existing
  `reader_direction_ltr`/`_rtl` strings rather than duplicating "LTR"/"RTL" a third time.

## Design decisions

- **`AppSettingsStore` takes a `DataStore<Preferences>` constructor param, not `@ApplicationContext
  Context`.** The plan's task 2 literally specified the latter (matching
  `DataStoreComicSettingsStore`'s shape), but that pattern's `Context.preferencesDataStore` delegate
  is a per-declaration-site singleton — the very first `Context` it's accessed with decides the
  backing file for the rest of the JVM process, which makes independent unit tests impossible. Given
  the plan's own Verification section requires an `AppSettingsStore` round-trip test, constructor
  injection of the `DataStore` directly (provided via one small `@Provides` in `AppSettingsModule`)
  was the only way to satisfy both asks; this doesn't reintroduce the interface/`@Binds` pattern the
  plan explicitly wanted to avoid — `AppSettingsStore` is still one concrete class.
- **`AppSettingsViewModel` is a separate class from `SettingsViewModel`.** The root VM needs to exist
  for the app's entire lifetime (it feeds the theme); `SettingsViewModel` also injects
  `PageExtractionCache`/`PageThumbnailStore` and runs a disk scan on init. Splitting them means the
  cache-size read only happens while the sheet is actually open.
- **Settings-sheet host state lives entirely inside `LibraryScreenContent`,** not threaded through
  `LibraryScreen` as a parameter — this exactly matches how `ManageLibrariesSheet`'s open/anchor state
  already worked, so the gear button is a drop-in sibling rather than a new plumbing shape.
- **Direction pill reuses `reader_direction_ltr`/`_rtl`** instead of adding a third "LTR"/"RTL" string
  pair (the reader menu and the comic-sheet editor already each have their own copy) — one more
  duplicate would have been the wrong kind of consistency.
- **`AppSettingsStoreTest` writes one field per test rather than both in one test.** AndroidX
  DataStore's file-backed storage renames a temp file onto the target on every `edit()`; issuing that
  rename twice in immediate succession against the same file is flaky on Windows JVM unit tests (a
  spurious "multiple instances of DataStore for this file" `IOException`, even with a single
  instance written to sequentially and awaited). Splitting into one write per test still fully covers
  "write each field then read back" and sidesteps the platform quirk entirely rather than working
  around it with a sleep.

## Known gaps

- **Device verification — closed (2026-12-28, Tab S11, #91).** The implementing session had no
  emulator. The 2026-08-10 device pass verified rotation re-anchoring, clearing the page cache
  (528 MB → 0 B with covers untouched), and scrolling to the last row at `fontScale 2.0` in
  landscape; RTL direction was covered by #27. The final bullet — Settings sheet and transitions
  collapsing under reduce-motion — was verified on 2026-12-28 under both the in-app **Reduce
  motion** toggle and system `animator_duration_scale = 0`. Two gaps caught during that pass were
  fixed and re-verified on device: `AnchoredGlassSheet` now fades in/out in place under
  `LocalReducedMotion` instead of running a 150 ms anchor rect morph, and
  `rememberIsReducedMotion()` now observes `ANIMATOR_DURATION_SCALE` live via `ContentObserver`.
- Deferred items from the plan's Scope section (light theme, cover-derived-colour toggle, default fit
  mode, grid density, the graduated `SettingsScreen`) remain out of scope — *no issue: deliberate*,
  and the settings surface's own follow-on backlog is the 2026-08-08 audit's Pass 3 (#32–#38).
