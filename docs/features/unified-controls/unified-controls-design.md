---
type: design
feature: unified-controls
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/unified-controls
---

# Unified Controls & Surfaces — Design

## Overview

Yatta's floating-glass chrome already spoke one language, but it stopped at the chrome: every
push-button was stock Material styled inline at its call site, so the hero's "Resume" and series
detail's "Read" — two buttons that should be twins — disagreed on fill *and* label color, and "Save"
agreed with neither. This pass introduces a shared button/dialog/sheet set in `ui/designsystem/` and
migrates all eight button call sites, the one dialog, and all four bottom sheets onto it. Purely
visual and structural: no handler, event, or state changed, and no dependency was added.

## What was built

- `ui/designsystem/YattaButton.kt`: `YattaPrimaryButton` (filled pill CTA), `YattaTonalButton`
  (quiet neutral), `YattaTextButton` (low-emphasis, `contentColor` param for destructive). All
  44 dp tall on `YattaShapes.button`, labelled in HankenGrotesk.
- `ui/designsystem/YattaDialog.kt`: the confirmation popup — pinned container/shape, `destructive`
  flag that tints the confirm label `error`.
- `ui/designsystem/YattaBottomSheet.kt`: two composables —
  - `YattaBottomSheet`, the thin container (shape + material only), and
  - `YattaActionSheet`, built on it, adding the shared header + divider + bottom insets.
- `ui/designsystem/YattaShapes.kt`: added `button` (pill), `sheet` (28 dp top), `dialog` (24 dp).
- `ui/designsystem/SheetAction.kt`: container made transparent (see decisions).
- Migrated: `HeroCarousel`, `SeriesDetailScreenContent`, `MetadataEditSheetContent`,
  `MetadataMatchReviewContent`, `SectionHeader`, `ReaderPage`, `CoverActionsSheet`,
  `PageActionsSheet`, `ManageLibrariesSheet`.
- `docs/features/design-language/design-language-plan.md` §5 reconciled (radius + token trap).

## Design decisions

- **One rule, two materials.** Glass (`FloatingGlass.kt`) stays exclusively for floating chrome over
  live art; anything modal over a dimmed scrim, plus in-content buttons, uses the container material.
  Explicitly *not* "glass everything" — glass buttons on glass sheets go muddy, and filled CTAs need
  a solid fill to stay the focal action. `FloatingGlass.kt` was not touched.
- **`surfaceContainer`, not `surface`.** The design doc's "`surface #15171C`" is a trap: `Color.kt`
  maps `surface` to the canvas `#0B0C0F`, and `#15171C` actually lives at `surfaceContainer`. Both
  the sheet and dialog pin it explicitly, which is also what makes them match each other — Material's
  sheet and dialog defaults resolve to *different* container tokens, which is how they drifted apart.
- **`SheetAction`/`ListItem` transparency.** M3's `ListItem` defaults its container to
  `colorScheme.surface` = the canvas `#0B0C0F`, which stamped a near-black band across every row of
  a `#15171C` sheet. This was a pre-existing latent mismatch that pinning the sheet lighter would
  have *worsened*; rows are now transparent so the sheet's material shows through. Confirmed on
  device.
- **Two sheet composables, not one.** The three action sheets are genuinely identical (header +
  divider + insets), but `MetadataEditSheetContent` is a near-full-height scrolling form that owns
  its own header (cover thumb + close) and its own footer insets — a single opinionated scaffold
  would have double-applied `navigationBarsPadding`. Splitting into a thin container + an action
  sheet built on it avoids coupling the header to the insets.
- **No `sheetState` param.** No caller passes one, and `SheetState` is `@ExperimentalMaterial3Api`,
  so exposing it would force an `@OptIn` on every caller. The opt-in is now contained inside
  `YattaBottomSheet`; the four sheets each dropped theirs.
- **`contentColor` is a parameter on the primary button.** The hero draws white over an arbitrary
  cover-seed fill while series detail draws `onPrimary` over the accent. Deriving it would have
  silently restyled one of them; the param preserves both while unifying shape, metrics, and type.
- **Tonal uses `tertiaryContainer`.** Material's `FilledTonalButton` default resolves to this theme's
  `secondaryContainer` = `#5A2A14`, a muddy brown. The reader is true-black and accent is reserved
  for primary actions, so the neutral `#2A2E36` is the right register for retry.
- **`MetadataMatchReviewContent`'s `OutlinedButton` left alone.** The plan originally proposed folding
  it into the tonal button; review found it is a `DropdownMenu` anchor, not a CTA — converting it
  would have destroyed the picker affordance.

## Verification

`assembleDebug`, `ktlintCheck`, and `test` all pass. No existing test references these composables.
A grep confirms the only raw Material controls left in `ui/` are inside the new wrappers and the
documented dropdown anchor.

Verified on device (Samsung, R5GL12L4B2A):
- Library — "Resume" renders as a seed-tinted pill with a white label; "See all" is an accent text
  button; the floating-glass top cluster is unaffected.
- Series detail — "Start Reading" is an accent pill matching Resume's silhouette.
- `CoverActionsSheet` — pinned `#15171C` container with 28 dp top corners, clearly distinct from the
  canvas, with no near-black `ListItem` bands.

## Known gaps

- **Not visually verified on device** — *closed by later passes, and by deletion.* `YattaDialog`'s
  remove-library confirm was deliberately not driven here (a misfired tap would drop a library root
  while the device was in active use); the 2026-08-10 pass then exercised `ManageLibrariesSheet`'s
  inline confirm strip on hardware — no second scrim, honest copy, Cancel works — which is the same
  destructive-confirm surface. The `MetadataEditSheet` container no longer exists: it was retired
  into the ComicSheet ([[unified-modals-design]]), device-verified 2026-07-18 and again in the
  polish-18 pass. `ReaderPage`'s retry button remains unseen on hardware, but it is
  no longer unrendered: `ReaderScreenGoldenTest` drives `loadPage` to a deterministic
  `PageResult.Failed`, so a real `PageErrorTile` — retry button included — is captured in the
  goldens at all three size classes.
- ~~**`clampSeed` still unimplemented.**~~ **Corrected + closed 2026-07-17.** This claim was wrong:
  `clampSeed` shipped in `78702ac` and was applied by the reader. The real defect was that only
  1 of 4 seed consumers used it (polish-10 V5/I7) — the hero CTA passed the raw swatch. Fixed in
  the follow-on seed-guardrail pass: see [[unified-controls-seed-guardrail-design]]. What that pass
  left approximated is #89.
- **Reader chrome untouched** — *no issue: out of scope here, and since superseded.* `PageTracker`
  and `BoundaryOverpull` were bespoke hand-rolled glass when this landed; the reader's own chrome
  language was then redone in [[polish-15-reader-bottom-chrome-design]] and
  [[reader-display-panel-design]].
