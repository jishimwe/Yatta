---
type: design
feature: settings-language
status: complete
tags:
  - type/design
  - status/complete
  - feature/settings-language
---

# Settings — Language Pass: Design

## Overview

Shipped all seven scoped tasks (B1, C1, C2, C3, C4, A4, plus the semantics/golden update) as seven
commits (`cb6bdd0`, `ee0dd8d`, `7b197d4`, `0557c07`, `323d800`, `bbc489c`, `4622271`, plus a follow-up
fix `eeacb83`), landing after `[[settings-truth-plan]]` as required by the plan's four hard couplings.
No new behaviour — every control already reached something once settings-truth landed A1 — this pass
changed how the controls announce themselves, what they're built from, and what they say.

Both `YattaSlidingPillToggle`s in `SettingsSheetContent` (reading direction, title language) were
retired in favor of `GlassSegmentedControl`; the pill itself was fixed first and lives on at its one
remaining call site, the comic sheet's reading-direction field.

## What was built

- **`YattaSlidingPillToggle` announces itself as a choice (B1, task 1).** New required `groupName`
  parameter (placed before `modifier`, so no call site can silently keep the old unannounced
  behaviour). `Modifier.selectableGroup()` on the options `Row`; each option's `.clickable` replaced
  with `.selectable(selected, role = Role.RadioButton, onClick)`; each option's semantics merged
  (`mergeDescendants = true`) into `contentDescription = "$groupName, $label"`. The comic sheet's
  reading-direction field (`ui/comic/ComicSheetFieldSections.kt:167`) passes
  `groupName = stringResource(R.string.metadata_edit_section_reading)` — no new string, reusing the
  section header it already sits under.
- **Reading direction becomes a `GlassSegmentedControl` (C1 + B1, task 2).** Two new vendored Phosphor
  drawables (`ph_arrow_line_right.xml` → `YattaIcons.DirectionLtr`,
  `ph_arrow_line_left.xml` → `YattaIcons.DirectionRtl`), neither `autoMirrored` since the glyph denotes
  the comic's reading direction, not the layout's. Three new strings
  (`settings_reading_direction`, `reader_direction_ltr_name`, `reader_direction_rtl_name`); the
  segmented control's visible `labelProvider` keeps the existing short `reader_direction_ltr`/`_rtl`
  ("LTR"/"RTL") while `nameProvider` gives TalkBack the full name. New
  `ui/settings/SettingsDisplayNames.kt` holds the `@Composable` label/name providers, modelled
  file-for-file on `ui/reader/ReaderDisplayNames.kt`.
- **Title language: four strings and the same control family (C2 + C1, task 3).** Four new
  sentence-case strings (`settings_title_language`, `_english`, `_romaji`, `_original` — "Original"
  replacing the enum constant `Native`) serve as both `labelProvider` and `nameProvider`. Three new
  drawables (`ph_text_aa.xml` → `LanguageLatin`, `ph_translate.xml` → `LanguageRomanized`,
  `ph_globe_hemisphere_east.xml` → `LanguageOriginal`). The "Title language" group label stays,
  deliberately — see Design decisions.
- **One shared toggle row, announced as a Switch (B2 + C3, task 4).** New
  `ui/designsystem/SheetToggleRow.kt`: `Modifier.toggleable(role = Role.Switch)` on the whole
  `ListItem` row plus a display-only `Switch` (`onCheckedChange = null`), merging into one announced
  node instead of two. Colors rebuilt as a complete, glass-derived set — unchecked track `RecessFill`,
  unchecked border `RecessBorder`, unchecked thumb `GlassMutedColor`, checked track `primary`, checked
  thumb `onPrimary` — replacing the old no-op `checkedTrackColor` override and the un-audited opaque
  `surfaceContainerHighest`/`outline` unchecked pair. `SettingsSheetContent`'s private
  `ReduceMotionRow` deleted in favor of calling `SheetToggleRow`.
- **Clear becomes a tonal button (C4, task 5).** The page-cache row's `Clear` is `YattaTonalButton`;
  the cover-thumbnail row keeps `YattaTextButton` behind its confirm strip. Landed as part of
  settings-truth's `654af17` (that plan created both rows in the same edit), so this task's own commit
  (`323d800`) is the no-op check the plan anticipated — recorded here for the pass's own bookkeeping.
- **Snap the first real value instead of animating to it (A4, task 6).** `SettingsUiState` gained
  `settingsLoaded: Boolean = false`; the `combine` block in `SettingsViewModel` sets it `true` on every
  real emission (it cannot run before `appSettingsStore.settings` has a value), so only the `stateIn`
  `initialValue` is the synthetic unloaded default. `SettingsSheetContent` wraps the animated children
  — not the scrolling `Column` itself — in `key(uiState.settingsLoaded) { … }`, so the flip forces a
  fresh recompose (no enter transition, `Switch` initializes at its value) without resetting scroll
  position.
- **Tests and goldens (task 7).** `SettingsSheetContentTest` rewritten: `pickingRtlEmitsTheDirectionChange`
  now finds the segment by `onNodeWithContentDescription` instead of the old short-label text query
  (an unselected `Segment` renders no text); new `isSelected`/`isNotSelected` cases for both segmented
  controls; the reduce-motion row asserted as a single `Role.Switch` node via `assertIsOn`/`assertIsOff`.
  New `YattaSlidingPillToggleTest` (three cases: selected/unselected state, group+value announcement,
  click-by-announcement). Three goldens re-recorded in CI (`2aebe2f`): `SettingsSheetGoldenTest.phone`,
  `.tabletLandscape`, and the `SettingsSheetContentPreview` sweep. A follow-up commit (`eeacb83`)
  removed a bad `assertExists` import the new pill test had picked up.

## Design decisions

- **The seed question: settings passes the theme accent, not a cover seed.** `GlassSegmentedControl`
  requires `selectedColor`/`onSelectedColor` with no default, and settings has no cover to seed from.
  Both segmented controls in `SettingsSheetContent` pass `MaterialTheme.colorScheme.primary` /
  `colorScheme.onPrimary` — not `clampSeedFill`/`onSeedColor`, which exist only because a *seed* has no
  fixed on-color. This isn't a new visual: `YattaSlidingPillToggle`'s `indicatorColor` already
  defaulted to `colorScheme.primary` and settings passed no override, so the selected pill was already
  brand orange before this pass — the migration changed the shape, not the fill. `GlassSegmentedControl`'s
  KDoc was amended to name settings as the one caller allowed to pass `primary`/`onPrimary` on an
  unseeded surface, correcting the audit's claim that this is the state `ReaderDisplayPanelContent`
  says "cannot happen in production" (that declaration is scoped to reader chrome, not the component).
- **The "Title language" group label survives, deliberately, as the pass's one exception to "controls
  state their own value."** No glyph vocabulary distinguishes English from Rōmaji from the original
  script; with the label gone, a row reading `[Aa] [文] [globe]` under "Reading" would read as an
  app-language switch — a different and more alarming setting than what it is.
- **`YattaSlidingPillToggle`'s two omissions relative to `GlassSegmentedControl`** — no `role` on its
  `.selectable`, no `selectableGroup()` on its `Row` — were fixed in task 1's own edit rather than
  copied forward, even though the audit cited `GlassSegmentedControl` as the model to follow.
- **Re-tokenizing `YattaSlidingPillToggle`'s recess (item 7 of Not doing) was left alone**, as
  scoped — it still fills with `Color.White.copy(alpha = 0.04f)` rather than `RecessFill`, a real but
  separate defect on the wrong side of `SheetTray.kt`'s "darker, never lighter" rule, deliberately not
  touched in a pass about settings.
- **No `@ExperimentalMaterial3Api` anywhere in this pass** — `Switch`, `SwitchDefaults.colors`, and
  `ListItem` are all stable in the pinned material3 version, consistent with this codebase's standing
  rule of opting into that annotation nowhere.

## Tests

`SettingsSheetContentTest` (rewritten cases per task, listed above), new `YattaSlidingPillToggleTest`
(3 cases), `SettingsViewModelTest`'s `settingsLoaded` cases (created by settings-truth's E1, consumed
here). Three goldens re-recorded in CI — never recorded locally, per
`[[reference-robolectric-pixel-sampling]]`'s standing warning that a Windows-recorded PNG poisons the
committed set.

## Known gaps

- **Nothing in this pass was run on a device.** TalkBack is the one thing the semantics tests
  approximate rather than prove — `assertIsSelected` plus a `contentDescription` match is not the same
  as hearing "Reading direction, Left to right, selected" spoken aloud. The plan's own closing note
  asks whoever gets a device next to sweep the sheet with TalkBack on, in both LTR and an RTL system
  locale, and confirm the direction arrows do not mirror. Still outstanding — folded into the same
  device-debt backlog as `[[settings-truth-design]]` and the rest of the 2026-08-08 settings work.
- Pass 3 content (N7's "use for all comics" promotion, D3's global-filter row, the reading-mode app
  default, the Library/Metadata/About groups, D4/D5/N10 from the original audit) remains unstarted, as
  scoped.