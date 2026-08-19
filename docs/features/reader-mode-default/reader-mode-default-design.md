---
type: design
feature: reader-mode-default
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-mode-default
---

# Reader Mode App Default — Design

Closes **#36** (settings audit Pass 3): reading direction resolves through a four-rung chain ending
at an app-wide default; reading mode had no such rung at all — `ReaderViewModel.open()` hardcoded
`ReadingMode.Single` as the seed for a comic with no saved `ComicSettings` row. Built to the plan at
`reader-mode-default-plan.md`, which the settings audit (`docs/settings-audit-2026-08-08.md`,
proposition P1) had already specified down to the call shape.

## What was built

**`AppSettings.defaultReadingMode`** (`model/AppSettings.kt`) — a new field, default
`ReadingMode.Single` (matching the previous hardcoded behavior, so nothing changes for anyone who
never touches the new setting). **`AppSettingsStore`** gained `KEY_DEFAULT_READING_MODE` and
`setDefaultReadingMode`, parsed into the `settings` flow the same way `defaultReadingDirection` is.

**`ReaderViewModel.open()`** now reads `appSettingsStore.settings.first()` once into a local
`appSettings` val — shared by both the existing `resolveReadingDirection` rung-4 lookup and the new
`readingMode = saved?.readingMode ?: appSettings.defaultReadingMode` fallback, rather than issuing
two separate DataStore reads.

**`SettingsSheetContent`**'s Reading group gained a second `GlassSegmentedControl`, directly under
the existing direction control, using `ReadingMode.entries` and the same
`readerModeIcon`/`readerModeShortName`/`readerModeName` helpers `ReaderDisplayPanelContent` already
calls for the per-comic picker — the audit's own proposition named this exact reuse. `readerModeIcon`
moved from `ReaderDisplayPanelContent.kt` (where it was `private`) into `ReaderDisplayNames.kt`
(as `internal`, alongside `readerModeName`/`readerModeShortName`) so both call sites can use it — the
same co-location `SettingsDisplayNames.kt`'s `directionIcon`/`directionShortName`/`directionName`
already have for direction.

**`SettingsViewModel`**: `SettingsUiState.defaultReadingMode` + `SettingsEvent.SetDefaultReadingMode`,
wired into the `combine` block and `onEvent` exactly like `SetDefaultReadingDirection`.

**String**: `settings_reading_mode` ("Reading mode") — its own resource, not a reuse of the reader
chrome's `reader_menu_mode`, matching how `settings_reading_direction` is already its own resource
distinct from any reader-side string.

## Design decisions

**No reader-chrome promotion affordance.** #32 added a long-press "use for all comics" on the
direction pill because direction already had a rung to write into. Mode has no floating pill in the
reader top bar — only the display panel's picker — so there is no natural long-press target, and the
issue didn't ask for one. If a "promote this comic's mode to the default" affordance is wanted later,
it's a separate, #32-shaped issue.

**`resolveReadingMode`, `inferAndApplyReadingMode`, and the per-comic pin path are untouched.** The
new default only supplies the *initial, unpinned* seed value for a comic that's never been opened. In
practice it's inert for `Single`/`Spread`: the window-width effect in `ReaderScreenContent`
recomputes the Single⇄Spread choice purely from window geometry the moment the reader composes,
ignoring whatever the seed was, as long as the mode is unpinned — which a freshly-seeded comic always
is. The setting is felt for `WebtoonVertical`/`ContinuousHorizontal`, the two modes that resolver
deliberately leaves alone. This is why the plan didn't attempt to prune the segmented control down to
"only the options that matter" — `ReadingMode.entries` is the same list the per-comic picker already
shows, and restricting the app-default control to a different subset would be a second kind of
surprise, not a fix for the first.

**`inferAndApplyReadingMode`'s tall-page heuristic still runs after the default is seeded**, and can
still override it (e.g. a default of `ContinuousHorizontal` with a comic whose first pages are
tall-aspect gets flipped to `WebtoonVertical`). This is pre-existing behavior — the heuristic already
overrode the previous hardcoded `Single` the same way — not something this change introduced or was
asked to fix.

## Known gaps

- **No device verification.** Settings-sheet layout changes are exactly the kind of thing that reads
  correctly in a unit/instrumented test and still surprises on a real tablet (glass control rendering,
  scroll behavior, TalkBack announcement of the new segmented control alongside the existing one).
  Tracked as [#62](https://github.com/jishimwe/Yatta/issues/62) (`needs-device`).
- **The Settings golden fixture (`SettingsSheetGoldenTest`) needs re-recording.** The new row changes
  the sheet's rendered layout; the CI-recorded golden predates it, so the next `verifyRoborazzi` run
  in CI will fail until `record-goldens.yml` is dispatched. Tracked as
  [#63](https://github.com/jishimwe/Yatta/issues/63).
