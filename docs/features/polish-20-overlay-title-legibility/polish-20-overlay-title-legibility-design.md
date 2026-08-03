---
type: design
feature: polish-20-overlay-title-legibility
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-20-overlay-title-legibility
  - polish-backlog
---

# Overlay cover titles — legibility on light artwork (F2) — Design

## Overview

Shipped the plan's fix as-is: `CoverBottomStrip`'s overlay scrim is now two pieces with different
jobs — a fixed-height ramp that fades in *above* the title, then the title strip's own background,
which never starts below the alpha floor that clears WCAG AA. No layout change at the `CoverCard`
call site; the taller scrim just covers more of the art, exactly as the plan's geometry math
predicted (48 dp → 80 dp of the 240 dp of art at the one production rail call site, before Task 7's
one-line adjustment brought it back down for short titles).

## What shipped

- **`ui/designsystem/CoverScrim.kt`** (new) — the tokens and their derivation:
  - `CoverScrimRampHeight = 32.dp` — fixed in dp, not a gradient fraction (see below).
  - `CoverScrimTopAlpha = 0.62f` — the floor for every pixel a glyph can land on. White text over
    `Black.copy(alpha = a)` composited over pure white clears WCAG AA iff `a >= 0.535`; 0.62 buys
    ~38% headroom (6.21:1) to absorb antialiased glyph edges.
  - `CoverScrimBottomAlpha = 0.88f` — the card's bottom edge; also clears AA on its own, and only
    ever deepens relative to the top.
  - `CoverScrimRamp()` — a `Box` painting the transparent → `CoverScrimTopAlpha` ramp.
  - `coverTitleScrimBrush()` — the strip's own `CoverScrimTopAlpha` → `CoverScrimBottomAlpha`
    background brush.
  - All four are plain `val`/functions, **not `const val`** — this project's ktlint
    `property-naming` rule requires `SCREAMING_SNAKE_CASE` for any top-level `const val`
    regardless of type (confirmed empirically: it fired on the `Float` alpha tokens too, not just
    the `String`/`Int` ones), and this codebase's convention for design tokens (`CoverCardMinWidth`,
    `CoverProgressSeamHeight`, …) is already a plain `val` for exactly this reason. Deviates from
    the plan's literal `const val` in the code block; identical at the call site either way.
- **`ui/designsystem/CoverBadges.kt`** — `CoverBottomStrip` now composes an outer `Column` (the
  ramp, when overlay, then the title block) instead of one `Column` with a single background
  brush; `CoverTitleTestTag = "cover_title"` on the title `Text` for the contrast probe to find it
  without depending on measured geometry (same precedent as `CoverCard`'s `testTag("cover_card")`).
- **`roborazzi/YattaComposePreviewTester.kt` + `YattaGoldenContent.kt`** — the Coil preview stub
  gained a `coverColor` parameter (`YattaPreviewCoverColor` default, new
  `YattaPreviewLightCoverColor = 0xFFFAF8F5` near-white paper) so a golden or test can stand a
  component in front of light artwork instead of the brand-orange stub. `YattaPreviewAsyncImageHandler`
  (a fixed `val`) became `yattaPreviewAsyncImageHandler(color: Int)` (a function) to carry the
  parameter; the eight existing trailing-lambda call sites are unaffected.
- **`ui/designsystem/CoverCardOverlayContrastTest.kt`** (new) — the proof: renders a real
  `CoverCard(titleStyle = Overlay, title = "")` over pure-white artwork, samples every pixel inside
  `CoverTitleTestTag`'s bounds (converted from `getBoundsInRoot()` via `composeTestRule.density`),
  and asserts `contrastRatio(Color.White, pixel) >= 4.5f` for all of them, reporting the minimum
  ratio found on failure. Measured minimum on the shipped tokens: **7.34:1** — higher than the
  tokens' own 6.21:1 floor because the title's own top edge sits `Spacing.sm` (8 dp) inside the
  strip's background, by which point the gradient has already deepened past `CoverScrimTopAlpha`.
- **`ui/designsystem/CoverScrimTest.kt`** (new) — the pure-math companion: `CoverScrimTopAlpha` and
  `CoverScrimBottomAlpha`, composited over white via `Color.compositeOver`, both clear
  `WCAG_AA_NORMAL_TEXT = 4.5f`; the bottom alpha is asserted `>=` the top.
- **`roborazzi/CoverCardGoldenTest.kt`** (new) — `overlay_lightArtwork` (the actual repro) and
  `caption_lightArtwork` (the control, pinning the untouched branch), both at
  `YattaDeviceQualifiers.PHONE` only — the card is width-pinned and doesn't reflow with window
  size, so a second qualifier would repin the same layout at a different density.
- **Task 7 — `minLines = if (isOverlay) 1 else 2`** — shipped as its own commit
  (`d733980`, separate from the fix). Caption mode keeps `minLines = 2` (it equalises card heights
  across a grid); Overlay's strip floats inside the art `Box` and doesn't affect card height, so a
  one-line title no longer carries a second line's worth of scrim it doesn't need.
- **`design-language-plan.md` §6 → CoverCard** — one new **Do** bullet recording the ≥4.5:1
  guarantee and the ramp-above-not-through-the-text rule. Nothing else in that file touched (its
  pre-existing "no 2-line title under grid covers" / "single-line caption" drift is unrelated and
  explicitly out of scope).

## Why the ramp is dp, not a gradient fraction

The title strip's own height is not fixed: 1 vs. 2 title lines, the optional inline progress bar,
and font scale (`fontScale = 2.0` roughly doubles the text block) all change it. A gradient stop
expressed as a *fraction* of the strip's height would therefore slide down into the text exactly
when the text needs the scrim most — a taller strip pushes a fractional ramp's opaque tail further
down, re-exposing the top of a two-line title to a lighter part of the ramp. A `32.dp` ramp is
immune to that: its boundary is a fixed distance above the strip regardless of how tall the strip
grows, so the strip's own background — which never starts below `CoverScrimTopAlpha` — is the only
thing a glyph is ever drawn on.

## What the three test layers each guarantee

- **`CoverScrimTest`** (pure JUnit, no Robolectric) — the two tokens themselves clear AA when
  composited over white. Cheapest to run, and fails immediately if a future edit walks either token
  back toward the old broken defaults, with no Robolectric render needed to notice.
- **`CoverCardOverlayContrastTest`** (Robolectric, plain `./gradlew test`) — the actual geometry, at
  real render time, over the worst-case background. This is the one that would have caught F2: it
  doesn't just check the tokens are sound, it checks the ramp and the strip background actually
  land where the title is. Gates every push through `ci.yml`.
- **`CoverCardGoldenTest`** (Roborazzi, CI-recorded only) — freezes one visual rendering of the fix
  so a future change to `CoverBottomStrip`'s layout can't silently reintroduce the bug without a
  human reviewing a golden diff. Doesn't prove the contrast guarantee on its own (Haze/graphics
  quirks aside, a human still has to look at the PNG), which is exactly why the pixel-probe test
  above exists as the actual proof.

## Deferred (unchanged from the plan's Scope)

- **High-contrast mode** (`rememberIsHighContrast()`) — could push the scrim further toward opaque,
  but the default already clears AA; wiring a composition-local read into pure tokens for a
  nice-to-have on top of that was left out.
- **`CoverSelectionBadge`'s `Excluded` ring** (~1.1:1 over white art) — same defect class as F2,
  different component, match-mode-only. Logged as its own finding, not fixed here.
- **`design-language-plan.md`'s pre-existing "no 2-line title / single-line caption" drift** —
  known, unrelated, deliberately not reconciled by this pass.

## Deviations from the plan

- **Tokens are plain `val`, not `const val`** (see above) — required by this project's ktlint
  `property-naming` rule, which flags top-level `const val` PascalCase names regardless of value
  type (confirmed it fires on `Float` literals, not just `String`/`Int`). No behavioural difference.
- **The contrast probe captures via `captureRoboImage`, not `captureToImage()`** — the plan's
  literal recipe. `androidx.compose.ui.test.captureToImage()`'s `forceRedraw` waits on a
  `ViewTreeObserver.OnDrawListener` that never fires under this project's Robolectric setup,
  timing out after 2000 ms (`ComposeTimeoutException`), confirmed empirically. Roborazzi's own
  `captureRoboImage` (the same AWT-canvas mechanism every golden test in this suite already uses
  under `GraphicsMode.NATIVE`) captures a real bitmap reliably; forcing
  `RoborazziOptions(taskType = RoborazziTaskType.Record)` makes it write unconditionally to a
  scratch temp file (never a committed golden) regardless of which Gradle task invoked `test`. The
  assertion itself — every pixel in the title's bounds must clear 4.5:1 against white — is
  unchanged.

## Verification

`ktlintCheck`, `assembleDebug`, and `test` all green (626 unit tests total — this plan's three new
classes add 5: 1 in `CoverCardOverlayContrastTest`, 2 in `CoverScrimTest`, and 2 in
`CoverCardGoldenTest` that render-but-don't-capture under plain `test`). `app/src/test/screenshots` stayed clean
throughout — no golden was recorded or verified locally. Goldens are recorded by the orchestrating
session via `record-goldens.yml` after this lands; expected churn is exactly the plan's table
(the two new `CoverCardGoldenTest` goldens, `CoverCardKt.CoverCardOverlayRailPreview`'s preview
golden, and `LibraryScreenGoldenTest`'s three `loaded_*` goldens — the recently-added rail is the
one production `CoverTitleStyle.Overlay` call site). Manual on-device verification (a light-cover
rail, at a large font scale) is still outstanding — no emulator in the implementing session.
