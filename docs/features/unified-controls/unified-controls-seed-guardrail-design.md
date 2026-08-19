---
type: design
feature: unified-controls
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/unified-controls
---

# Seed Contrast Guardrail — Design

## Overview

Closes [[polish-10-cover-layout-revisit-design]]'s **V5** (HIGH): the ≥4.5:1 cover-seed contrast
guard was applied by only 1 of 4 seed consumers, so the hero's Resume CTA drew a hardcoded white
label on a raw Palette swatch — ~1.4:1 on pastel covers. Every seed consumer now routes through a
role-appropriate clamp, and the fill case is guaranteed by construction.

## The correction that framed this work

Two prior docs (and my own note in `YattaButton.kt`) claimed *"`clampSeed` is unimplemented."*
**That was false.** `clampSeed` shipped in `78702ac` with the reader-tracker work and was correctly
applied at `ReaderScreen.kt:35`. The actual defect was narrower and worse: the seed has **three
distinct roles**, they were all being served by one helper designed for exactly one of them, and
three consumers simply skipped it.

## The trap: `clampSeed` is unsafe for fills

The obvious fix — call `clampSeed(seed, onColor = Color.White)` for the CTA — **produces an
invisible button.** `clampSeed`'s fallback chain is accent → `onCanvas`, but:

- `#FF6B35` vs white = **2.84:1** → fails the 4.5 bar
- so it falls through to `onCanvas` `#F2F3F5` → a **near-white fill under a white label**

That is worse than the 1.4:1 bug it was meant to fix. `clampSeed`'s fallbacks only make sense when
the seed is *ink on a dark background*, which is the reader's case. [[design-language-plan]] §2's
stated fill rule inherited the same flaw and has been corrected.

## What was built

- `ui/designsystem/CoverSeedColor.kt`:
  - `clampSeedFill(color)` — band-clamp only, **no contrast fallback** (a fill has no fixed on-color).
  - `onSeedColor(fill)` — returns black or white, whichever contrasts more.
  - `contrastRatio` / `toHsl` / `hslToColor` — pure-Kotlin internals.
  - `clampSeed` doc updated to state it is ink-only and to point at the fill path. Behavior
    unchanged — the reader depends on its ≥4.5:1-vs-black guarantee ([[polish-15-reader-bottom-chrome-design]]).
- `ui/designsystem/HeroCarousel.kt` — CTA now `clampSeedFill` + `onSeedColor`; eyebrow, active dot,
  and progress bar now `clampSeed` (ink).
- `ui/designsystem/YattaButton.kt` — corrected the stale "unimplemented" note.
- `app/src/test/.../CoverSeedColorTest.kt` — 7 tests.

## Design decisions

- **Derive the label from the fill, don't bend the fill to a pinned label.** `onSeedColor` is
  **provably ≥4.58:1 for any opaque fill**: contrast-vs-black rises with luminance while
  contrast-vs-white falls, and the curves cross at 4.58 — so taking the better of the two has a hard
  floor above WCAG AA. It also *preserves the cover's character*, where forcing white would require
  darkening the seed to near-black. This is strictly stronger than §2's original rule, which could
  fail outright.
- **Three roles, three helpers.** Ink (`clampSeed`) / fill (`clampSeedFill` + `onSeedColor`) /
  ambient (blend toward canvas). Collapsing them is the root cause of V5.
- **Clamp at the point of use, memoized.** The hero's CTA and its ink both derive from the same raw
  seed but need different clamps, so each use site clamps with `remember(seedColor)` rather than the
  source pre-clamping into one value that cannot serve both.
- **Pure Kotlin, not `ColorUtils`.** This module sets `unitTests.isReturnDefaultValues = true`, so
  `ColorUtils` (which calls into `android.graphics.Color`) silently returns **0** under unit test —
  assertions would pass against garbage. The new math uses Compose's `luminance()` and hand-rolled
  HSL so the guarantee is genuinely testable without Robolectric.

## Verification

`assembleDebug`, `ktlintCheck`, `test` pass. The 7 new tests ran (7 passed, 0 skipped — confirmed in
the XML report, not inferred from a green build). The sweep test walks 36 hues × 11 saturations ×
11 lightnesses (4,356 fills) and asserts the worst case still clears the 4.58 floor.

Verified on device (Samsung, R5GL12L4B2A) against real cover art. The Air Gear hero seeds to teal
`#499CB6`; sampling raw pixels shows the label is now `#000000`, not white:

| | contrast |
|---|---|
| old pinned white on `#499CB6` | **3.13:1** ❌ |
| new `onSeedColor` → black | **6.71:1** ✅ |

## Known gaps

All three are now tracked as **#89** — one issue, since they are the same drift (a stated seeding
rule the code doesn't follow) in three places:

- **Ambient half not touched (#89).** §2's "blend 75–85% toward `canvas`" for the hero glow is still
  approximated by `seedColor.copy(alpha = 0.35f)` + a 0.40 black overlay. That treatment outlived
  `HeroBackdrop` and moved into `HeroGround.kt:181`/`:184` unchanged. No text sits on the raw glow
  (the overlay and scrims carry readability), so this is not a contrast defect — but it does not
  match the stated rule.
- **`SeriesPageGridViewModel.kt:97` (#89)** calls `paletteCache.seedColorFor` directly, bypassing
  `rememberCoverSeedColor`. Not audited in this pass.
- **`clampSeed`'s hardcoded hex (#89)** (`CoverSeedColor.kt:81` `parseColor("#FF6B35")`, `:86`
  `Color(0xFFF2F3F5)`) is re-parsed on every call and duplicates `Color.kt`'s brand ramp. Left
  alone — untouched behaviour the reader depends on; worth a separate cleanup.
