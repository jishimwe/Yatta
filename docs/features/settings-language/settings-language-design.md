---
type: design
feature: settings-language
status: implemented
tags:
  - type/design
  - status/implemented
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

## Correction — C1 was half-shipped (2026-08-09)

A review of this pass against the audit artifact found **C1 closed at the container and left open at
the caption**, which is the inversion of the lesson §6 was written from: the reader's display panel
failed three times because the defect was the captions, and this pass changed the control and kept
them. Three concrete symptoms, all now fixed:

- **Four `SheetGroupLabel`s, not three.** "Title language" carried a section-weight label of its own,
  making a caption for one control a structural peer of Storage / Reading / Appearance. The audit's
  C1 fix was explicit that only the three real sections keep a label.
- **The controls still did not state their subject.** `settings_reading_direction` ("Reading
  direction") existed but **rendered nowhere** — it reached TalkBack only, as `groupName`. A sighted
  user saw a section headed "Reading" over a segment reading `LTR`.
- **The app's own precedent was already the answer.** `ui/reader/PageFilterSection.kt`, shipped four
  days earlier, states it in its KDoc: "the label sits *beside* the control rather than stacked above
  it… Stacked captions over full-width controls are what made this panel's parent read as a settings
  form."

The fix is a new `designsystem/SheetControlRow.kt` — label left, control right, one line, weighted
1 : 1.5 so both rows share an internal column and the segmented control's width stays constant across
selections (its KDoc's requirement). Title language became a row under Reading, so the sheet has three
sections again; it moves to a Metadata group when Pass 3 adds the write-consent toggle beside it.
`SheetGroupLabel` is now used only for real sections.

Two further defects found in the same review, neither claimed by either design doc:

- **Both storage rows' Clear buttons announced identically** ("Clear, button") — for the free page
  recovery tool and for the one that blanks every cover. The old test admitted it, reaching them by
  `onAllNodesWithText(...)[0]` / `[1]`. Both now carry a distinguishing `contentDescription`, which
  wins over the merged `Text` so the eye keeps the short word.
- **Storage rows ran to three lines each** — label, size, then a sentence of prose — where the
  artifact drew one (`148 MB · rebuilds as you read`). Now one line, and the cost fragment is appended
  only to a real number: "Couldn't read · rebuilds as you read" was a contradiction.

Verified `ktlintCheck assembleDebug testDebugUnitTest lintDebug compileDebugAndroidTestKotlin` green
and `SettingsSheetContentTest` **14/14 on `pixelTabletApi34`**, including two new cases (three section
headings exactly; the two Clears announce distinctly) and the pre-existing `fontScale = 2.0` scroll
case, which is the one that proves the label column wraps rather than clipping the group out of reach.
**The three settings goldens are stale and must be re-recorded in CI.**

## Design decisions

- **~~The seed question: settings passes the theme accent, not a cover seed.~~** *(Revisited by #26
  — see below.)* `GlassSegmentedControl` requires `selectedColor`/`onSelectedColor` with no default,
  and settings has no cover to seed from. Both segmented controls in `SettingsSheetContent` pass
  `MaterialTheme.colorScheme.primary` / `colorScheme.onPrimary` — not `clampSeedFill`/`onSeedColor`,
  which exist only because a *seed* has no fixed on-color. This isn't a new visual:
  `YattaSlidingPillToggle`'s `indicatorColor` already defaulted to `colorScheme.primary` and settings
  passed no override, so the selected pill was already brand orange before this pass — the migration
  changed the shape, not the fill. `GlassSegmentedControl`'s KDoc was amended to name settings as the
  one caller allowed to pass `primary`/`onPrimary` on an unseeded surface, correcting the audit's
  claim that this is the state `ReaderDisplayPanelContent` says "cannot happen in production" (that
  declaration is scoped to reader chrome, not the component).
  **Decided 2026-08-12, fixed 2026-08-13 (#26):** passing `primary`/`onPrimary` straight through was
  the defect, not a sanctioned exception — it put a raw, unclamped fill under a hand-tuned label color
  instead of the guaranteed-contrast pair every other seeded control gets. `SettingsSheetContent` now
  runs the fixed brand accent through `clampSeedFill`/`onSeedColor` like every cover-seeded caller;
  see [[design-language-plan]] §2 for the corrected rule (seeded everywhere, the two-tier split is only
  about where the seed color comes from).
- **~~The "Title language" group label survives, deliberately, as the pass's one exception to
  "controls state their own value."~~** *(Superseded by the correction above.)* The reasoning — no
  glyph vocabulary distinguishes English from Rōmaji from the original script, so an uncaptioned
  `[Aa] [文] [globe]` under "Reading" would read as an app-language switch — was **right about the
  need for the words and wrong about where to put them**. The name is still there; it sits beside the
  control on the same line instead of above it at section weight, which was the whole distinction §6
  draws.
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
here). Three goldens re-recorded in CI — never recorded locally: a Windows-recorded PNG poisons the
committed set, since `verifyRoborazzi` compares against Linux-recorded goldens.

## Known gaps

- **The device sweep happened — closed by #27 (2026-08-13).** The plan asked whoever got a device
  next to sweep the sheet with TalkBack on, in both LTR and RTL, and confirm the direction arrows do
  not mirror. All three were done and recorded on #27: `SheetToggleRow` focuses as **one** node with
  the ring enclosing the whole row (TalkBack never stopped on the thumb/track views — the part a
  node dump alone could not establish); both segmented controls expose exactly one `checked=true` per
  group in both directions; and under RTL the selected pill still reads `LTR` with its arrow pointing
  right, so position mirrors and meaning does not. Two honest limits from that pass, recorded rather
  than papered over: **no speech was transcribed** (verification is structural — roles, checked
  state, and which node TalkBack focused), and the RTL half used a **per-app** locale
  (`cmd locale set-app-locales … ar-SA`), not a system locale, because
  `settings put global debug.force_rtl 1` does nothing on this Android 16 build. Layout direction is
  what the app consumes, so the same code path was exercised. The pass also turned up #46 (the
  interpolated size splitting from its unit under RTL), since fixed.
- Pass 3 content (N7's "use for all comics" promotion, D3's global-filter row, the reading-mode app
  default, the Library/Metadata/About groups, D4/D5/N10) was unstarted here as scoped — *no issue
  needed on this doc:* it has since shipped as #32–#38, with the two remaining device checks tracked
  as #60 and #62.
