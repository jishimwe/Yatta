---
type: design
feature: reader-display-panel
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-display-panel
---

# Reader Display Surface — Design

## Overview

The reader's ⋮ button no longer opens anything. It **unfolds the chrome**: two floating-glass
segmented controls (reading mode, fit) and three 44 dp circles (auto-crop, filters, page actions),
right-aligned under the button on the top bar's own 18 dp gutter and 10 dp gap, with the ⋮ itself
becoming the ✕ that folds them away.

This is the fourth attempt at this surface and the first that changes the *frame* rather than the
styling. Device-verified on a Tab S11 Ultra in portrait and landscape, LTR and RTL, single/spread/
webtoon, on both a cover-seeded comic and one whose grey cover falls back to brand accent.

## Why the first three passes failed

They were all the same shape: a small panel with controls in it. The record —

1. Material `DropdownMenu` — bypassed `GlassModalHost` entirely.
2. `YattaActionSheet` task panel, 620 dp, filters inline — read as a Material settings screen.
3. Same panel, cover-seeded palette and pill chips — fixed *which colours*, not the form.
4. 340 dp anchored cluster, filters one level down — smaller, still a form.

Each pass fixed its stated defect and the result still looked wrong, which is the signature of a
wrong frame rather than a wrong parameter. The frame was: **a menu is a list of the names of
things.** "Reading mode" over four chips. "Fit" over a pill. "Auto-crop margins" beside a switch.
Meanwhile every other control in the reader is *the thing itself* — the direction pill says `LTR`,
the dock says `217/223` and `6 left`, and each costs one tap and states its own value. The Display
panel was the only place in the reader where you went to a page about settings, and no amount of
restyling a page about settings stops it being one.

Pass 4's screenshot makes it concrete: six full-width controls stacked under grey captions, a title
row with a ✕, three saturated seed slabs shouting equally, over a third of the page covered.

## What was built

**The reframing:** display controls are chrome. Reading direction had already proved the pattern —
the plan itself called it "the one display control worth a single tap mid-page" — so the fix was to
generalise it rather than to build a better container around its siblings.

- **`designsystem/GlassSegmentedControl.kt`** (new) — a 44 dp glass pill on the same
  `floatingGlassSurface` recipe as `FloatingGlassPill`. Unselected segments are glyph-only; the
  **selected segment grows to carry a word** on a seeded lozenge. That growth is the whole trick: it
  is what lets four options live in ~200 dp without becoming four cryptic icons, and it is what
  removes the group label — the control that reads `Spread` does not also need a caption saying
  "Reading mode". Growth animates through `Modifier.animateContentSize(Motion.effectsIntSize)`, a
  *layout* modifier, because Haze re-samples only on placement passes.
- **`reader/ReaderDisplayCluster.kt`** (new) — mode control, fit control, and a row of three
  circles. Wrapped in one `AnimatedVisibility` on `YattaTransitions.chromeIn/chromeOut { -it }`, so
  it unfolds downward out of the ⋮ and degrades to a fade under reduced motion for free.
- **`FloatingGlassCircle`** gains `selected`/`selectedColor`/`onSelectedColor` and a `Role.Switch`
  when selected — this is how auto-crop wears its state instead of needing a label beside a switch.
- **`ReaderTopBar`** becomes a `Column`: the existing row, then the cluster. The ⋮ swaps to ✕ while
  unfolded, which is why the cluster needs no header — the header was a third of the old surface.
- **Nine new Phosphor glyphs**, in two deliberately separate families so the two controls never read
  as one eight-button row: **mode is page shapes** (`file`, `book-open`, `rows`, `columns`), **fit is
  arrows** (`arrows-out-line-horizontal/vertical`, `frame-corners`, `sparkle`), plus `crop`,
  `sliders-horizontal` and `dots-three`.
- **Deleted:** `ReaderDisplayPanel.kt`, `ReaderDisplayPanelContent.kt`,
  `ReaderDisplayPanelSections.kt`, `GlassChoiceChip.kt`, and the strings `reader_display_title`,
  `reader_display_filters_group`, `reader_display_direction`, `reader_filters_open`,
  `reader_toggle_semantics`.

Footprint: roughly 250 × 160 dp of a 1056 × 1691 dp portrait window — about 2 %, against the old
panel's ~31 % × 31 %.

## Design decisions

- **Reading direction is not mirrored into the cluster.** Mirroring made sense when the panel was a
  separate *place*; once the cluster is the top bar continued, a second copy three shapes away is
  duplication. The pill stays where it is.
- **Unselected glyphs sit at `GlassContentColor.copy(alpha = 0.82f)`, not `GlassMutedColor`.** Found
  on device: that token is tuned for text beside brighter text, and a 19 dp line glyph has far less
  ink to spend — over a white comic page the 62 % white composited to roughly 3.4:1 and the unselected
  glyphs went ghostly on exactly the bright pages this control exists to fix. Selection is carried by
  the seeded lozenge, so the alternatives need not also be dim.
- **Page actions gets `dots-three` (horizontal), not `MoreVert`.** ⋮ *is* the display button; an
  identical glyph three rows beneath it, meaning something else, was the first thing that read wrong
  on device. Filters gets `sliders-horizontal` rather than `Image`, which already means "set as
  cover" in both the page and comic sheets.
- **The cluster stays unfolded behind the sheets it opens.** Both circles carry `modalAnchor` and the
  sheet anchors to them, so folding the chrome away would strand the modal on an origin that no
  longer exists — the bug the old panel's guard list existed to work around. Because the cluster
  never dismisses itself, the anchor-before-dismiss ordering trap cannot arise here at all.
- **`displayExpanded` is `rememberSaveable`**, matching `gridExpanded` — a rotation is exactly when
  someone reaches for these controls.
- **Filters stay a task panel one level down.** They are eight rarely-used sliders; they are a real
  job, not a chrome value, and §6's task-panel family is the right home. See Known gaps.

## Fixed along the way

- **`showComicInfo` joins both `LoadedReader` guard lists.** It had been in neither since the sheet
  was added — flagged twice in the plan as "known, unverified". Back over an open comic sheet
  receded the whole reader instead of closing the sheet, and the chrome auto-hide ran underneath it.
  Both guard lists were being rewritten for `displayExpanded` anyway; leaving one half-correct would
  have been worse than fixing it.

## Verification

`ktlintFormat` / `ktlintCheck` / `assembleDebug` / `testDebugUnitTest` all green. On the Tab S11
Ultra (1056 × 1691 dp portrait, 1691 × 1056 dp landscape, density 1.75):

- Cluster unfolds under the ⋮ and folds back; ✕ swap correct.
- Mode `Single → Spread → Webtoon` all apply; the lozenge moves and re-labels; the pick pins (the
  window-driven resolver leaves it alone).
- Fit and auto-crop apply live; auto-crop lights seeded, black-on-amber, matching the dock's pill.
- Filters and page actions open anchored to their own circles, with the cluster intact above.
- Back chain: filters → cluster → reader, one step each.
- Webtoon hides the direction pill; the cluster is unaffected.
- Landscape: auto-spread, RTL comic, and a grey-cover comic correctly falling back to brand accent.

## Known gaps

- **The page-filter panel is still Material inside** — `ListItem` switches, Material `Slider`s whose
  bipolar (−1..1) tracks fill from the left, so a neutral 0 reads as "half on". It is one tap from
  the cluster and it is the surface that now looks least like the app. Deliberately left: it is a
  task panel by the §6 grammar, and rebuilding a second surface in this pass is how the previous
  three passes each grew a tail. **Recommended next**: a centre-origin track and compact rows.
- **`ReaderScreenContent.kt` is 560 lines**, over the 300-line cap. Pre-existing (554 before this
  change); `LoadedReader` needs its own split, tracked with the rest of the line-cap drift in
  [[audit-housekeeping-plan]].
- **Roborazzi goldens are unrecorded.** Two previews were deleted and three added
  (`GlassSegmentedControlPreview`, `ReaderDisplayClusterPreview`,
  `ReaderTopBarDisplayExpandedPreview`); goldens are recorded in CI only and were already stale
  before this change. `record-goldens.yml` needs a dispatch.
- **Arrow-key traversal across segments** is untested; the segments are `selectable`, so focus
  should work, but no keyboard pass was run.
