---
type: plan
feature: reader-mode-default
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/reader-mode-default
---

# Reader Mode App Default - Plan

## Task board

- [x] `AppSettings`/`AppSettingsStore` gain `defaultReadingMode`
- [x] `ReaderViewModel.open()` falls back to the app default instead of hardcoded `Single`
- [x] Settings sheet gets a reading-mode `GlassSegmentedControl` under the existing Reading group
- [x] Strings
- [x] Tests (`AppSettingsStoreTest`, `ReaderViewModelTest`, `SettingsSheetContentTest`)

## Context

Issue #36 (settings audit Pass 3): reading *direction* resolves through a four-rung chain
(`resolveReadingDirection`) that ends at an app-wide default (`AppSettingsStore.defaultReadingDirection`).
Reading *mode* (Single/Spread/Webtoon/ContinuousHorizontal) has no such rung — `ReaderViewModel.open()`
hardcodes `ReadingMode.Single` as the fallback when a comic has no saved `ComicSettings` row, so a
library that's mostly webtoon-style manhwa makes the reader re-derive (or the user re-pick) the mode
on every first open. The settings audit named this directly (`docs/settings-audit-2026-08-08.md`
§"Propositions", P1): *"The mode control is `GlassSegmentedControl` called with `ReadingMode.entries`
— the reader's display panel already calls it that way, so it is a copied call site, not a new
component."*

This is a narrower fix than #32 (`reader-direction-default-promote`): #32 added a long-press
*promotion* affordance because direction already had an app-default rung to write into. Mode has no
rung at all yet — this plan adds it and wires it into `open()`'s fallback and the Settings sheet. No
reader-chrome promotion affordance is in scope; the issue only asks for the rung to exist.

## Scope

**Included:**
- `AppSettings.defaultReadingMode: ReadingMode` (default `Single`, matching today's behavior) +
  `AppSettingsStore.setDefaultReadingMode`.
- `ReaderViewModel.open()`: `readingMode = saved?.readingMode ?: appSettings.defaultReadingMode`
  (hoisting one `appSettingsStore.settings.first()` read shared with the existing
  `defaultReadingDirection` lookup, rather than two separate reads).
- A `GlassSegmentedControl<ReadingMode>` row in `SettingsSheetContent`'s Reading group, directly
  under the existing direction control — the exact call shape `ReaderDisplayPanelContent` already
  uses (`ReadingMode.entries`, `readerModeIcon`/`readerModeShortName`/`readerModeName`).

**Excluded:**
- Any reader-chrome "use for all comics" promotion affordance (that shape is #32's, not asked for
  here — mode has no equivalent floating pill to attach a long-press to; it lives only in the
  display panel's picker).
- Any change to `resolveReadingMode`'s window-width logic, `inferAndApplyReadingMode`'s webtoon
  aspect-ratio heuristic, or the per-comic pin/persist path (`readingModePinned`) — all correct as
  designed; this only adds a new source for the *initial, unpinned* seed value.
- A default fit mode or default page filters (also named in the audit's same paragraph) — separate,
  unrelated settings; not this issue.

## Approach

Mirrors `defaultReadingDirection` exactly on the data side (`AppSettings`/`AppSettingsStore`), and
mirrors `ReaderDisplayPanelContent`'s existing `GlassSegmentedControl` call on the UI side — the
audit's own proposition already specifies this is a copied call site. No new component, no new
resolver rung structure: `resolveReadingMode` continues to own the window-width Single⇄Spread
auto-switch untouched (a seed of `Spread` behaves identically to a seed of `Single` for an unpinned
comic, since that effect recomputes purely from window geometry the moment the reader composes — the
practical effect of this setting is felt for `WebtoonVertical`/`ContinuousHorizontal`, the two modes
the resolver deliberately leaves alone). `inferAndApplyReadingMode`'s tall-page heuristic is
untouched and can still override the seeded default on a truly new comic, exactly as it already
overrides the previous hardcoded `Single` — that pre-existing interaction isn't this issue's concern.

## Tasks

1. **`model/AppSettings.kt`**: add `val defaultReadingMode: ReadingMode = ReadingMode.Single`.
2. **`data/AppSettingsStore.kt`**: add `KEY_DEFAULT_READING_MODE` (`stringPreferencesKey`), parse it
   into `settings` the same way `KEY_DEFAULT_READING_DIRECTION` is (`runCatching { ReadingMode.valueOf(it) }`,
   falling back to `ReadingMode.Single`), add `suspend fun setDefaultReadingMode(mode: ReadingMode)`.
3. **`ui/reader/ReaderViewModel.kt`** (`open()`): hoist the existing
   `appSettingsStore.settings.first()` call into a local `appSettings` val, read
   `appSettings.defaultReadingDirection` from it (unchanged value, just relocated) and
   `appSettings.defaultReadingMode` for the `readingMode` fallback.
4. **`ui/settings/SettingsViewModel.kt`**: add `defaultReadingMode: ReadingMode = ReadingMode.Single`
   to `SettingsUiState`; add `SettingsEvent.SetDefaultReadingMode(mode: ReadingMode)`; wire it into
   the `combine` block and `onEvent`'s `when`, mirroring `SetDefaultReadingDirection` exactly.
5. **`ui/settings/SettingsSheetContent.kt`**: add a second `GlassSegmentedControl` inside the same
   `key(uiState.settingsLoaded)` block as the direction control (own `SheetControlRow`, own
   `groupName`), importing `ReadingMode` and the `readerModeIcon`/`readerModeShortName`/`readerModeName`
   helpers from `ui.reader.ReaderDisplayNames` (internal, same module).
6. **Strings**: `settings_reading_mode` ("Reading mode").
7. **Tests**:
   - `AppSettingsStoreTest`: `writing the default reading mode persists and reads back` (mirrors the
     existing direction test — one write per test, per that file's Windows-DataStore-flake comment).
   - `ReaderViewModelTest`: `open falls back to the app default reading mode when no comic setting is
     saved` (mirrors the existing direction test of the same shape). No "saved wins over default"
     test needed — `open restores saved settings from store` already exercises that path for mode.
   - `SettingsSheetContentTest`: mirror `pickingRtlEmitsTheDirectionChange` /
     `selectedReadingDirectionSegmentReportsIsSelectedAndTheOtherDoNot` for the new mode control.

## Verification

- `ktlintFormat` / `ktlintCheck` clean
- `assembleDebug` succeeds after each layer
- `test` passes, including the new cases above
- `verifyRoborazzi` will fail locally regardless (Windows/CI-only golden gate, per `CLAUDE.md`); the
  Settings golden fixture's layout changed by the new row needs re-recording via `record-goldens.yml`
  before the next CI run — noted as a design-doc known gap.
- Manual: open a never-before-read comic after setting the Settings sheet's reading mode to Webtoon —
  it opens in `WebtoonVertical` with no per-comic pick required.
