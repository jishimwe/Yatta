---
type: design
feature: settings-about
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/settings-about
---

# Settings About Row - Design

## Overview

Settings gained a fourth group, About, below Appearance: one info row showing
`"<versionName> (<versionCode>) · <buildType> · <gitSha>"` and one tappable "Licenses" row that
opens a new full-screen nav destination listing the three bundled third-party license texts
(`bricolage-grotesque-OFL.txt`, `hanken-grotesque-OFL.txt`, `phosphor-icons-MIT.txt`) in full.
`app/build.gradle.kts` now enables `buildFeatures.buildConfig` and adds a custom
`BuildConfig.GIT_SHA` field (`git rev-parse --short=8 HEAD` at configuration time, `"unknown"` if
git is unavailable) — the field #37's issue body asked to add "once, for both" this row and #41
(crash-visibility)'s eventual crash-report header. Closes #37.

## What was built

- `app/build.gradle.kts` — `gitSha` config-time val via `providers.exec`; `buildConfig = true`;
  `buildConfigField("String", "GIT_SHA", ...)`; `sourceSets { getByName("main") { assets.srcDirs(
  files("$rootDir/licenses")) } }` wiring the repo-root `licenses/` directory into the app's
  packaged assets directly (no file duplication).
- `ui/settings/AboutLicenses.kt` — `BundledLicense` + the 3-entry `BUNDLED_LICENSES` constant list.
- `ui/settings/SettingsViewModel.kt` — `SettingsUiState` gained `versionName`/`versionCode`/
  `buildType`/`gitSha`, defaulted directly to `BuildConfig.*` (not threaded through `combine()` —
  they're compile-time constants, not `DataStore`-backed); `SettingsEvent.OpenLicenses` (a no-op in
  the ViewModel's own `onEvent`, intercepted one layer up).
- `ui/designsystem/SheetInfoRow.kt` — new row: label + optional supporting text, optional `onClick`
  + `trailingContent`, no leading-icon slot. Non-interactive unless `onClick` is passed.
- `ui/settings/SettingsSheetContent.kt` — the About group, built from two `SheetInfoRow`s.
- `ui/settings/SettingsSheet.kt` — intercepts `SettingsEvent.OpenLicenses` (dismiss, then invoke a
  new `onOpenLicenses` callback) before forwarding anything else to the ViewModel.
- `ui/settings/AboutLicensesViewModel.kt` / `AboutLicensesScreen.kt` /
  `AboutLicensesScreenContent.kt` — a `RecentlyAddedScreen`-shaped nav destination
  (`Routes.ABOUT_LICENSES = "settings/licenses"` in `YattaNavHost.kt`): `Loading`/`Loaded` states,
  the three license texts read off `IoDispatcher` from the packaged assets and flat-scrolled (no
  expand/collapse) in a `LazyColumn`.
- `ui/library/LibraryScreen.kt` / `LibraryScreenContent.kt` — `onOpenLicenses` threaded through to
  `SettingsSheet`.
- Tests: `AboutLicensesViewModelTest` (Robolectric — proves the `sourceSets` → APK-assets wiring
  works end-to-end by reading the real bundled files through the real code path); two new
  `SettingsSheetContentTest` cases (tapping Licenses emits `OpenLicenses`; the version row renders
  the composed string from fixture values); the pre-existing `showsAllThreeSectionGroups` /
  `titleLanguageIsARowUnderReadingNotASectionOfItsOwn` / large-font-scale scroll tests updated for
  a fourth section and a new last row.
- `docs/dependencies.md` / `docs/features/crash-visibility/crash-visibility-plan.md` — small
  corrections: the vendoring procedure now notes `BUNDLED_LICENSES` as a second place a newly
  vendored license needs adding; crash-visibility's Excluded bullet reworded now that
  `BuildConfig.GIT_SHA` exists (it's just not consumed there yet).

## Design decisions

- **Build-identity fields are `SettingsUiState` default parameter values, not `combine()` inputs.**
  Version/build/git-SHA can't change while the process is alive, unlike the `DataStore`-backed
  fields, which need the `settingsLoaded`/`WhileSubscribed` machinery to avoid a stale-read window.
  Kotlin re-evaluates a default argument on every constructor call, so every `SettingsUiState(...)`
  — the real `combine()` output and the synthetic pre-`stateIn` initial value alike — carries the
  correct build identity with zero additional plumbing.
- **`licenses/` is wired in place, not duplicated.** `docs/dependencies.md` already documented
  repo-root `licenses/` as the one vendoring location; pointing the app module's `main` assets
  source set at it directly (`sourceSets { getByName("main") { assets.srcDirs(files("$rootDir/
  licenses")) } }`, a sibling of the existing `androidTest`/schemas wiring in the same file) means a
  newly vendored license only ever needs adding in one place — `BUNDLED_LICENSES` — rather than two.
- **`SheetInfoRow`, not `SheetAction`, for the Licenses row.** No row anywhere in the settings sheet
  has a leading icon (`StorageRow`, `SheetControlRow`, `SheetToggleRow` are all icon-less), and
  `SheetAction`'s `icon` parameter is required, which would have indented just this one row's
  headline text relative to everything above it. `SheetInfoRow` gives both About rows the same
  anatomy — label, optional supporting text, optional `onClick` + `trailingContent` — with no
  forced leading icon, so they align on the sheet's one left edge. This also sidesteps
  `YattaIcons.Info` already being reused for the reader's page-info glyph and `CoverCard`'s
  metadata-diff action.
- **`SettingsSheet` intercepts `OpenLicenses`, not `LibraryScreenContent`.** Dismissing the sheet
  before navigating away is the sheet's own concern; `LibraryScreenContent` shouldn't need to know
  that opening Licenses implies closing the modal underneath it. `SettingsViewModel.onEvent` still
  carries an explicitly-commented no-op branch for `OpenLicenses`, required for the sealed
  interface's exhaustiveness even though the real UI wiring never actually forwards that case to it.
- **Explicit literal fixtures everywhere a preview or golden renders build info — including a
  hand-written golden test, not just `@Preview`s.** `GIT_SHA` changes on every commit;
  `generateComposePreviewRobolectricTests` auto-generates a golden from every `@Preview` under
  `ui/`, and `SettingsSheetGoldenTest` (`app/src/test/java/.../roborazzi/`) is a **hand-written**
  Roborazzi golden that also constructs a real `SettingsUiState` — easy to miss because it isn't a
  `@Preview`. Both `SettingsSheetContentPreview` and `SettingsSheetGoldenTest` now pass fixed
  literal `versionName`/`versionCode`/`buildType`/`gitSha`, and `AboutLicensesScreenContentPreview`
  uses fixed fixture license text rather than a real asset read. Missing this wouldn't fail a local
  build or `test` run at all — it would only show up as a CI golden flake on the *next* commit.
- **Licenses screen is a flat scroll, no expand/collapse.** Three short/medium license texts
  (28–94 lines each) don't earn a new interaction state; a `LazyColumn` of header-then-monospace-
  body item pairs, mirroring `RecentlyAddedScreen`'s chrome shape, is simplest.
- **Scope stayed to the three already-vendored asset licenses**, per an explicit decision with the
  user: not a full enumerated OSS-dependency license list (would need a new plugin, e.g.
  `mikepenz/aboutlibraries` — a real new-dependency call out of scope for a Pass-3 polish item).

## Process note

This plan went through an explicit two-agent pipeline before implementation: an Opus review verified
the draft plan against the real source and the real Gradle 9.5 API (decompiling the actual
`gradle-core-api-9.5.0.jar` to confirm the `providers.exec` chain, and checking this repo's own
`app/build/intermediates/` to confirm the assets/Robolectric wiring claims) before a Sonnet
implementer built it. That pass caught two things that would have broken the build or silently
broken CI — `sourceSets { main { ... } }` doesn't compile via the Kotlin DSL's
`NamedDomainObjectContainer` (no type-safe accessor), and the hand-written `SettingsSheetGoldenTest`
needed the same explicit-literal treatment as the `@Preview` — plus the row-alignment issue and a
misattributed citation of `crash-visibility-plan`'s threading pattern, both fixed above.

## Device verification (2026-08-18)

Closes #48. Checked on a real Tab S11 Ultra (adb, debug build at commit `199892d`):

- About group renders correctly at the bottom of the scrollable Settings sheet; the version row
  reads `dev (1000) · debug · 199892d6` — confirms `BuildConfig.GIT_SHA` is wired to the real HEAD
  commit, not a stale/placeholder value.
- Licenses row navigates to `AboutLicensesScreen`; all three bundled texts (Bricolage Grotesque,
  Hanken Grotesk, Phosphor Icons) render completely and legibly, full body included.
- Back button returns to the library with the Settings sheet closed (not re-opened) — the
  `SettingsSheet`-intercepts-`OpenLicenses` design above behaves as intended.

**Found + fixed**: the bundled `.txt` files are pre-wrapped plain text (lines up to 98 chars), so
the body `Text` — never given `fillMaxWidth()` — sized itself to its widest existing line (~576dp)
and rendered flush-left, leaving roughly the right half of the tablet's screen empty. Legible, but
not the "full-screen" feel the destination is meant to have, and inconsistent with how the rest of
the app fills tablet width. Fixed by capping the header + body at `LicenseColumnMaxWidth = 640.dp`
and centering via the `LazyColumn`'s `horizontalAlignment` — same `widthIn(max).fillMaxWidth()`
pattern `GlassSheet.kt` already uses. No effect on phones (available width there never reaches the
cap). Re-verified on device after the fix.

## Known gaps

- **Roborazzi goldens not yet recorded (no issue — this is the standing `record-goldens.yml`
  process CLAUDE.md already documents for every visual change, not a defect specific to this
  feature).** This change alters three existing goldens (`SettingsSheetGoldenTest.phone`,
  `.tabletLandscape`, `SettingsSheetContentPreview`) and adds one new one
  (`AboutLicensesScreenContentPreview`). `record-goldens.yml` is `workflow_dispatch`-only by design
  ("recording is a deliberate act — a curator reviews the diff before trusting it," per the
  workflow's own comment), so it's left for a human to dispatch after this lands, rather than
  triggered automatically here. `verifyRoborazzi` will fail in CI on this commit until that's done.
