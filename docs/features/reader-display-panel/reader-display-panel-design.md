---
type: design
feature: reader-display-panel
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-display-panel
---

# Reader Display Panel — Design

## Overview

The reader's ⋮ opens one anchored glass panel, ~300 dp wide and ~200 dp tall, holding three rows:
reading mode, fit, and a row of 44 dp circles (auto-crop · filters · page actions) with the ✕ at the
far end. No title, no group labels.

It took four builds. The first three were captioned settings forms of decreasing size; the fourth
deleted the container entirely and unfolded the controls as loose chrome. This is the fifth, and it
keeps what the fourth got right — controls that name their own selection — inside the container the
fourth should not have thrown away. Device-verified on a Tab S11 Ultra, portrait and landscape.

## The two things that were wrong, and they were different things

**Captions made it a form.** "Reading mode" over four chips, "Fit" over a pill, "Auto-crop margins"
beside a switch. A group label means the control cannot say what it is, so a line of prose says it
instead — and a column of labelled rows is what a settings screen *is*, at any width, in any
palette. Three passes restyled around this without touching it.

**But the container was never the problem.** Attempt 4 concluded that because the reader's chrome is
small floating shapes that state their own values, the display controls should become more of them:
⋮ unfolded two segmented pills and three circles into the top bar, no panel. It genuinely read as
part of the reader — and it added **five** floating shapes to a screen already carrying a back
circle, a title pill, a direction pill, the ⋮ and the page dock. Ten floating pieces at once.
Restraint and air (§1.3) is a budget, and a container is precisely the instrument that collapses N
controls into one shape. It also costs nothing to keep: the anchored container transform, predictive
back, drag, and the outside-tap dismiss all arrive free from `YattaBottomSheet`, and this surface
stops being the one thing in the app that opens unlike everything else.

So: keep the container, delete the captions.

## What was built

- **`designsystem/GlassSegmentedControl.kt`** — the piece that deletes the caption. The selected
  segment carries a word on a seeded lozenge; the others carry only their glyph. It **fills its
  parent's width and keeps it**: the selected segment takes what its word needs and the rest share
  the remainder, so the panel never reflows when you change mode ("Continuous" is twice "Single")
  and every row ends flush. Drawn as a recess, not a floating surface — a shadowed pill inside a
  shadowed sheet reads as mush.
- **`designsystem/SheetTray.kt`** gains named `RecessFill` / `RecessBorder`, so the tray, the
  segmented control and the panel's circle buttons share one recess palette instead of three copies
  of the same two alpha values.
- **`reader/ReaderDisplayPanel.kt`** — `YattaBottomSheet(maxWidth = 300.dp)`. Sized to its widest
  content, not to a fraction of the window: `AnchoredGlassSheet`'s 620 dp default put this over
  ~60 % of the page it adjusts, and even 340 dp crossed a third of a Tab S11 portrait window.
- **`reader/ReaderDisplayPanelContent.kt`** — the three rows. The ✕ shares the action row rather
  than owning a header strip: the anchored presentation draws neither scrim nor drag handle, so a
  visible way out is required (§6), but it need not cost its own 44 dp of height.
- **Eleven new Phosphor glyphs**, in two deliberately separate families so mode and fit never read
  as one eight-button row: **mode is page shapes** (`file`, `book-open`, `rows`, `columns`), **fit is
  arrows** (`arrows-out-line-horizontal/vertical`, `frame-corners`, `sparkle`), plus `crop`,
  `sliders-horizontal` and `dots-three`.
- **Deleted:** `ReaderDisplayPanelSections.kt`, `GlassChoiceChip.kt`, and the strings
  `reader_display_title`, `reader_display_filters_group`, `reader_display_direction`,
  `reader_filters_open`, `reader_toggle_semantics`.

## Design decisions

- **Reading direction is not mirrored into the panel.** It has a one-tap home in `ReaderTopBar`'s
  pill. Mirroring cost a fourth row for a control that is already the cheapest one in the reader.
  The tradeoff, stated because it is real: the anchored panel covers the top-right chrome while
  open, so changing direction means closing the panel first.
- **Page actions gets `dots-three` (horizontal), not `MoreVert`.** ⋮ *is* the button that opened
  this panel; the same glyph inside it, meaning something else, was the first thing that read wrong
  on device. Filters gets `sliders-horizontal` rather than `Image`, which already means "set as
  cover" in both the page and comic sheets.
- **Unselected glyphs sit at `GlassContentColor.copy(alpha = 0.82f)`, not `GlassMutedColor`.** Found
  on device: that token is tuned for text beside brighter text, and a 19 dp line glyph has far less
  ink to spend — over a white comic page the 62 % white composited to roughly 3.4:1 and the
  unselected glyphs went ghostly on exactly the bright pages this control exists to fix.
- **Filters stay a task panel one level down.** Eight rarely-used sliders are a real job, not a
  chrome value. It got the same anatomy pass immediately after — see below.

## The filter panel, same pass

Shipped straight after, because leaving it Material meant one tap from this panel landed you back in
the thing that had just been deleted.

- **Rows are `label · rail · value`, not caption-over-control.** The label sits beside the rail and
  the readout says what the row is doing, so nothing needs a line of prose above it. That is the
  same fix as the parent, applied to a surface that genuinely needs words (a rail cannot be a glyph).
- **Bipolar rails fill outward from the centre.** Material's track fills left-to-thumb, so a neutral
  brightness of 0 painted half the rail in the accent and read as "50 % on" — the single most
  misleading thing in the panel. Denoise (0..1) keeps a left origin, and a hairline tick marks the
  neutral point once a fill covers ground.
- **The slider is hand-rolled** (`PageFilterSlider.kt`). Supplying a custom `track`/`thumb` to
  Material's `Slider` requires `@ExperimentalMaterial3Api`, which this codebase opts into **nowhere**
  — worth knowing before reaching for it. Drawing the rail directly is also what lets it follow §6's
  `CoverProgress` recipe (seeded fill on a 20 % white track, legible over any page). It carries
  `ProgressBarRangeInfo` + `setProgress` semantics, and consumes its own down event so a drag that
  starts on a rail scrubs it instead of dragging the sheet toward dismissal.
- **Grayscale · sepia · sharpen are `GlassToggleChip`s in one row**, not three Material `ListItem`s
  with switches: 36 dp instead of 168 dp, and a lit chip says "on" in the same language as the
  seeded lozenge above.
- **No title, ✕ in the chips row.** It matches its parent. The ✕ rides with the chips rather than
  the buttons because sharing that row made "Use for all comics" wrap and left the pair uneven.
- `filterValueLabel` is pure and unit-tested (`PageFilterFormatTest`) — neutral prints a bare `0`,
  bipolar values carry an explicit sign, and the minus is U+2212 so a tabular-nums column does not
  twitch as a value crosses zero.

## Fixed along the way

- **`showComicInfo` joins both `LoadedReader` guard lists.** It had been in neither since the sheet
  was added — flagged twice in the plan as "known, unverified". Back over an open comic sheet
  receded the whole reader instead of closing the sheet, and the chrome auto-hide ran underneath it.

## Verification

`ktlintFormat` / `ktlintCheck` / `assembleDebug` / `testDebugUnitTest` green. On the Tab S11 Ultra
(1056 × 1691 dp portrait, 1691 × 1056 dp landscape, density 1.75):

- Panel opens anchored under the ⋮ and closes on ✕, back, and outside tap.
- Mode `Single → Spread → Webtoon → Continuous` all apply and stick, with the panel staying open;
  the lozenge moves and re-labels and the panel's width does not change.
- Fit applies live; auto-crop lights seeded, black-on-seed, matching the dock's own pill.
- Filters and page actions open anchored to their own circles; back returns one level at a time.
- Landscape and portrait; a cover-seeded comic and a grey-cover comic correctly falling back to
  brand accent; an RTL comic.

**A note on the device loop, because it cost an hour.** `adb shell input tap` fired within ~2 s of
opening the panel lands while the anchored container transform is still running, and the tap goes to
the outside-tap catcher instead of the control — which looks exactly like "the top row is dead" and
"changing mode closes the panel". Neither is true. Wait ~4 s after opening before tapping, and
confirm the panel is up with a `uiautomator dump` first.

## Known gaps

- **`ReaderScreenContent.kt` is over the 300-line cap.** Pre-existing; `LoadedReader` needs its own
  split, now tracked with the rest of the line-cap drift in **#69**.
- **Roborazzi goldens — recorded and green, 2026-08-19.** Closed. The panel previews and the new
  `GlassSegmentedControlPreview` / `GlassToggleChipPreview` are in the recorded set;
  `record-goldens.yml` run 32303557215 re-recorded what had drifted and CI run 32304009287 verified
  green on `97b9869` (#63).
- **Arrow-key traversal across the panel's segments → #90.** They are `selectable`, so focus should
  work, but no keyboard pass has been run on them. The 2026-08-13 window-adaptivity pass proved keys
  are inert *against the pager* while the panel is open and that the pager reclaims them on close —
  which is the opposite side of the same question, not this one.
