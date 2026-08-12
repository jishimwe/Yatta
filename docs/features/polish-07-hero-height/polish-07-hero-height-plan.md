---
type: plan
feature: polish-07-hero-height
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-07-hero-height
  - polish-backlog
---

# Polish 07 — Taller Home Top Panel / Hero - Plan

> Polish backlog item (§12 → Library & series): "Taller top panel? — to evaluate on device"
> (2026-06-30). This is a tuning spike, not a structural change.
>
> **✅ Resolved 2026-07-18 — on-device evaluation, no change needed.** User reviewed the home hero
> and series-detail header on device at the existing `rememberHeroHeight()` value (`(screenHeightDp
> * 0.40f).dp.coerceIn(220.dp, 600.dp)`, `ui/designsystem/HeroBackdrop.kt`) and is satisfied with the
> current proportion — it already reads as a focal point without crowding the grid. No parameter
> change made; the spike concludes the existing tuning is correct as-is.

## Context

The home hero and the series-detail header are sized by a single token,
`rememberHeroHeight()` (`ui/designsystem/HeroBackdrop.kt:138-141`):

```kotlin
fun rememberHeroHeight(): Dp {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return (screenHeightDp * 0.40f).dp.coerceIn(220.dp, 600.dp)
}
```

It is the single source of truth feeding three consumers, so changing it moves them together and
keeps them aligned:
- `LibraryScreenContent` — the grid's `topPadding = heroHeight + HeroCoverBottomOverflow` and the
  `HeroCarousel` height;
- `HeroCarousel` — its own box height and the foreground cover sizing;
- `SeriesDetailScreenContent.SeriesHeader` — the header height and `coverWidth`.

§12 asks whether the top panel should be **taller**, to be judged on the actual Tab S11.

## Scope

**Included:**
- Tune `rememberHeroHeight` (fraction and/or caps) and evaluate on device across the Tab S11's real
  window configurations.

**Excluded:**
- Any structural redesign of the hero or header (those landed in the library redesign —
  [[hero-fullbleed-design]], [[library-redesign-design]]).
- Per-surface height divergence — keep one shared token so home and series detail stay consistent.

## Approach

This is a **spike + on-device review**, so the plan is a small, reversible parameter change plus a
deliberate evaluation, not a build-and-ship feature.

- Try a larger fraction (candidates ~`0.45f`–`0.50f`) and/or a higher upper cap (candidate
  ~`640`–`680.dp`), keeping a sane lower `coerceIn` floor so short windows (split-screen, landscape
  phone-width DeX windows) don't let the hero crowd out the grid.
- **Prerequisite:** a taller hero **upscales the foreground cover more**, which amplifies the
  under-resolution issue [[cover-resolution-plan]] addresses. Land cover-resolution first (sharp
  covers) so the height judgment isn't confounded by blur.
- Verify all three consumers still derive from the token (they do today), so nothing needs manual
  re-alignment.

## Tasks

1. Confirm [[cover-resolution-plan]] has shipped (covers are sharp) so the on-device evaluation is
   about *proportion*, not *resolution*.
2. Adjust the fraction/caps in `rememberHeroHeight`.
3. Evaluate on the Tab S11 in portrait, landscape, split-screen, and DeX — check the hero feels like
   a focal point without pushing the first grid row off-screen, and that the `coerceIn` floor still
   protects short windows.
4. Lock the chosen value; note it in the design doc.

## Verification

- `assembleDebug` succeeds.
- Manual on device: the home top panel reads as a deliberate focal point at the chosen height across
  all four window configs, with no clipping/overflow and the grid still inviting below it; the
  series-detail header moves in lockstep and stays balanced.
