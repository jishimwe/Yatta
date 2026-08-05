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
  chrome value. See Known gaps.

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

- **The page-filter panel is still Material inside** — `ListItem` switches, and Material `Slider`s
  whose bipolar (−1..1) tracks fill from the left, so a neutral 0 reads as "half on". It is one tap
  from this panel and it is now the surface that looks least like the app. Deliberately left: it is
  a task panel by the §6 grammar, and rebuilding a second surface in this pass is how the earlier
  attempts each grew a tail. **Recommended next.**
- **`ReaderScreenContent.kt` is 561 lines**, over the 300-line cap. Pre-existing; `LoadedReader`
  needs its own split, tracked with the rest of the line-cap drift in [[audit-housekeeping-plan]].
- **Roborazzi goldens are unrecorded.** The panel previews changed and `GlassSegmentedControlPreview`
  is new; goldens are recorded in CI only and were already stale before this change.
  `record-goldens.yml` needs a dispatch.
- **Arrow-key traversal across segments** is untested; they are `selectable`, so focus should work,
  but no keyboard pass was run.
