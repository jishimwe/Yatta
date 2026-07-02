---
type: plan
feature: reader-tracker
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/reader-tracker
---

# Reader Tracker Bar — Plan

Replace the reader's bare Material `Slider` with **`PageTracker`** — a bottom-anchored
page-progress + scrub control that reads as a thin print rule at rest and turns precise under the
thumb. Chosen direction: **#2 "Refined" (a.k.a. "Hairline + Pulse")** from the Claude Design review
— Hairline's restraint with exactly one move borrowed from Pulse (the cover-seeded fill). Brand
orange never touches the reading surface; the progress fill is **cover-seeded**.

> Source handoff: `~/Downloads/# Yatta tracker bar design review/design_handoff_reader_tracker/`
> (`README.md` = the chosen-direction spec; `Tracker Bar Review.dc.html` = the three explored
> temperaments). This plan extracts that handoff into concrete Yatta/Compose work. Visual language
> inherits [[design-language-plan]]; integrates with [[reader-immersion-design]] chrome and
> [[reader-engine-design]] paging.

> **Reconciliation note.** The raw Direction-02 in the review file draws the playhead as a 1.5dp
> caret. The `README.md` handoff productizes #2 by upgrading that to a **14dp bordered circle** for
> easier targeting on a tablet. We follow the README (circle). Everything else matches Direction-02.

---

## 1. What changes (scope)

**In scope**
- New `ui/reader/PageTracker.kt` composable — the resting bar + scrubbing states + reduced-motion.
- Swap it in for the private `CollapsedSlider` inside `PageSelector.kt` (the **only** place the bar
  is rendered across all four modes). The expandable thumbnail grid (`ExpandedGrid` = the "Pages"
  sheet, Screen D) is **kept**.
- Cover-seed wiring into the reader so the fill/pill/playhead tint per book.
- Three rail behaviors (§5): horizontal/x for paged + continuous-horizontal (RTL-aware), vertical/y
  on the trailing edge for webtoon only.
- New string resources (no hardcoded strings).

**Out of scope (note, don't build here)**
- Sibling surfaces (series-detail resume, continue-reading covers) — covered in §8 as a follow-up;
  the existing `CoverProgress.kt` already does the cover sliver and can adopt the seed later.
- Removing the dead `ReaderBottomBar` in `ReaderControlSurface.kt` — out of scope, but flagged in §9.

---

## 2. Component: `PageTracker`

A bottom chrome control = a **numerals row** above a **hairline scrub track**. Quiet at rest,
exact under the thumb, one cover-seeded accent.

### Anatomy (top → bottom)

1. **Numerals row** — `Row`, `SpaceBetween`, centered, `paddingBottom = 10.dp`.
   - **Leading — current / total:** `"357"` at **24sp / 700** + `" / 533"` at **13sp / 500**
     tertiary `#6B7079`, shared baseline. Bricolage Grotesque, `tabularNums` on.
   - **Trailing group** — `Row`, `gap 14.dp`, centered:
     - **"176 left" pill:** 12sp / 600, text = seed, background = seed @ 12% alpha,
       `RoundedCornerShape(999.dp)`, padding `5.dp` v / `11.dp` h.
     - **Pages (grid) icon button:** 20dp `Icons.Filled.GridView`, tint `#A8ADB7`, ≥48dp hit area;
       opens the existing thumbnail grid (`setExpanded(true)`).
2. **Scrub track** — `Box`, visual height ~`18.dp`, **interactive height ≥48.dp** (see touch target).
   - **Base rail:** full-width, height `2.dp`, `#FFFFFF @ 14%`, vertically centered. Square ends.
   - **Fill:** leading edge → playhead, height `2.dp` (→ `3.dp` while scrubbing), color = **seed**.
     Anchored **left for LTR, right for RTL**.
   - **Volume ticks:** `1.dp` wide × `7.dp` tall verticals at issue/chapter boundaries,
     `#FFFFFF @ 20%`. Positions = each issue's first-page fraction (single-issue book → none).
   - **Playhead:** `14.dp` circle, fill = seed, `2.5.dp` solid `#000000` border (reads on the fill).
     Centered on the current fraction.

### Container / placement
- Sits in the reader's bottom chrome over pure black `#000000` (reader bg never changes).
- Reuse the existing `ReaderControlSurface` (Haze glass) backdrop — matches the top bar treatment;
  no new scrim needed.
- Padding: `16.dp` top / `20.dp` sides / `20.dp` bottom, **above** the gesture/nav inset
  (`navigationBarsPadding()`). Numerals→track gap `10.dp`.

---

## 3. States

| State | Spec |
|---|---|
| **Resting** | Numerals + pill visible. Fill `2.dp`. Playhead static. **No page card.** No looping/breathing animation (that was Pulse — rejected). Reads as a thin rule, not a chunky slider. |
| **Scrubbing** (finger down on track) | Fill thickens `2.dp → 3.dp`. A **page-number card** rises ~`30.dp` above the track, centered on and tracking the thumb. Numerals + pill update live to the scrub target. |
| **Release** | Card fades out, fill returns to `2.dp`, **page commits** (navigate/load) — only on drag-end, not every frame. |

**Page-number card** (scrubbing): background `#16171B`, border `1.dp #FFFFFF @ 10%`,
`RoundedCornerShape(12.dp)`, padding `7.dp` v / `12.dp` h, shadow `0 8 24 rgba(0,0,0,0.6)`.
Content: big page number (20sp / 700 / Bricolage / `tabularNums`) over `"of 533"` (10sp tertiary).

**Touch target (required):** the rail's interactive height is **≥48.dp** even though the visual
rail is 2–3.dp — wrap it in a 48.dp-tall transparent `Box` that owns the drag gesture. The grid icon
likewise gets a ≥48.dp hit area.

**Release → commit hand-off (required):** commit is async — `onSeekTo` → `scrollToPage` →
`PageChanged` → new `currentPage`. Keep rendering the local `scrubFraction` until the committed
`currentPage` actually catches up; snapping the playhead back to the old derived `fraction` the
instant the finger lifts makes it visibly jump back, then forward. Hold the scrub value until
`currentPage == scrubPage`, then release to the derived fraction.

---

## 4. Motion (Material 3, Compose-buildable)

"Hairline + Pulse" keeps Pulse's **data**, Hairline's **restraint** — no springy overshoot.

| Element | Trigger | Spec |
|---|---|---|
| Fill width follows thumb | drag | `tween(120, FastOutSlowInEasing)` (Material Standard) |
| Fill height 2→3.dp | press/release | `tween(120)` |
| Card opacity 0↔1 | press/release | `tween(120)` fade |
| Card horizontal position | drag | `tween(120, FastOutSlowInEasing)` |
| Playhead position | drag | tracks fill, same 120ms standard ease |

- Easing: `androidx.compose.animation.core.FastOutSlowInEasing`.
- **No** infinite/breathing animation (that's Pulse, not chosen).
- **Reduced motion (required):** when `LocalReducedMotion.current` is true, drop all `tween`
  durations to `0` (snap). Position still updates, card still shows — only the eased transitions go.
  No behavior lost. (`LocalReducedMotion` is the existing project hook; already used in
  `ReaderControlSurface`.)

---

## 5. Reading direction (must be correct)

Drive everything off a derived `fraction: Float` (0f..1f) + the reader's `readingMode` **and**
`direction`. The rail's *axis* is set by `readingMode`; its *anchoring / drag sign* by `direction`.
There are **three** rail behaviors, not two — `ContinuousHorizontal` is a horizontal `LazyRow` (it
scrolls on x and honors RTL via `reverseLayout`, `SinglePager.kt:319`), so it must **not** share the
webtoon vertical path:

| Rail behavior | When (`ReaderUiState.Loaded`) | Axis | Snap |
|---|---|---|---|
| **Horizontal, paged** | `readingMode ∈ {Single, Spread}` | x | yes (page / slot) |
| **Horizontal, continuous** | `readingMode == ContinuousHorizontal` | x | no |
| **Vertical** | `readingMode == WebtoonVertical` | y | no |

Within the two **horizontal** behaviors, `direction` sets anchoring:

- **LTR:** fill anchored left, grows right; playhead at `fraction`. Drag: `t = x / width`.
- **RTL:** fill anchored right, grows left; playhead at `1 - fraction` from left.
  Drag: `t = 1 - (x / width)`. Numerals row mirrors (`row-reverse`) so the count sits on the leading
  edge; page numbers themselves stay LTR-legible. **`ContinuousHorizontal` honors RTL too** — same
  anchoring / drag-sign rules as paged RTL, just no snap (commit is `scrollToItem`, page-granular).

The **vertical** (webtoon) rail sits on the trailing edge (same tokens: 2dp base, seed fill from top
= `fraction`, 14dp handle, **no** volume ticks). Drag axis = `y`. Because that y-drag now shares an
axis with both content scroll *and* the existing drag-up-to-open-grid gesture
(`gestureState.gridProgress`, wired in `ReaderScreenContent.kt:145`), the rail's ≥48dp hit-pad must
**own** vertical drags that begin on it and not bubble them to the grid opener; everything outside the
pad still opens the grid. (In the horizontal behaviors the track's x-drag is orthogonal to the grid
opener's y-drag, so a cross-axis split already separates them — but state it explicitly.) Bottom
numerals row may still show scroll progress; webtoon/continuous `fraction` is **page-granular**
(`firstVisibleItemIndex`), so the rail advances in page steps, not pixel-smooth — expected, not a bug.

---

## 6. State & derivation (no new VM fields needed)

Source of truth stays `currentPage` (Int) + `pageCount` (Int) from `ReaderUiState.Loaded`. Derive:

```
val lastIndex   = (pageCount - 1).coerceAtLeast(1)
val fraction    = currentPage.toFloat() / lastIndex          // 0f..1f
val displayPage = currentPage + 1                            // 1-based for UI
val remaining   = (pageCount - 1 - currentPage).coerceAtLeast(0)
val percent     = (fraction * 100f)                          // for sibling labels
```

- `isScrubbing: Boolean` — local `remember` state in `PageTracker`, set on drag start/end; drives
  fill thickness + card visibility. **Not** a VM field.
- During scrub, track a local `scrubFraction`/`scrubPage`; **commit** via the existing
  `onSeekTo(page)` on drag-end only. (Today `CollapsedSlider` commits every `onValueChange` — the
  new bar must defer to drag-end to avoid thrashing decode.)
- `onSeekTo` and `currentPage` are already in **content-page space** (`PageSelector` doc) — keep that
  contract; spread-slot mapping stays at the `SinglePager` call sites.

### Cover seed wiring
- **Resolve the seed in the stateful `ReaderScreen`, not `ReaderScreenContent`.** `ReaderScreenContent`
  is the pure / previewable composable — pushing `CoverPaletteCache` into its signature would leak into
  its two `@Preview`s and the testable contract. Instead: inject `CoverPaletteCache` into
  `ReaderViewModel` (process-wide `@Singleton`, so the shared LRU is preserved — today the reader graph
  does **not** inject it), expose it like `LibraryViewModel.paletteCache`, then in `ReaderScreen` call
  `rememberCoverSeedColor(coverThumbPath, viewModel.paletteCache)` + `clampSeed` and pass the finished
  `Color` down. `ReaderScreenContent` / `PageSelector` / `PageTracker` only ever see a plain `Color`.
- `coverThumbPath` is already plumbed nav → `ReaderScreen` → `ReaderScreenContent` (`YattaNavHost.kt:148`,
  `ReaderScreen.kt:40`). Thread the resolved color `ReaderScreenContent` → `LoadedReader` → each pager
  → `PageSelector` → `PageTracker` as `seedColor: Color`.
- **`clampSeed()` does not exist yet** — grep finds it only in planning docs; `CoverSeedColor.kt`
  returns the raw vibrant/dominant swatch, which can be neon or low-contrast on black. Building it is a
  real step, not a footnote: blend toward canvas + enforce ≥4.5:1 on `#000000` + reject neon, per
  [[design-language-plan]] §2. It is what makes the §10 "≥4.5:1 seed contrast" gate true. If that
  design-language guardrail is still unbuilt when this lands, ship `clampSeed` **here** alongside
  `PageTracker` (see §10 step 5).
- **Fallback:** until a seed resolves, use `MaterialTheme.colorScheme.primary` (matches
  `rememberCoverSeedColor`'s own fallback; also covers comics opened with no `coverThumbPath`). Brand
  orange `#FF6B35` stays chrome-only — never the fill.

---

## 7. Files to change

| File | Change |
|---|---|
| `ui/reader/PageTracker.kt` | **New.** `PageTracker(...)` + private `HorizontalTrack` / `VerticalTrack` / `ScrubCard`. Testable: expose pure `PageTrackerContent` driven by plain params (fraction, total, direction, seed, isScrubbing). |
| `ui/reader/PageSelector.kt` | Replace the body of `CollapsedSlider` with `PageTracker`. Add `seedColor: Color` to `PageSelector`; `readingMode` / `direction` are read from `state` at the call sites (pass through as needed for the rail axis/anchoring of §5). `ExpandedGrid` unchanged except the current cell adopts the seed ring + "NOW" label (§8). |
| `ui/reader/SinglePager.kt` | Add `seedColor` to **all four** pager composables (`SinglePager`, `SpreadPager`, `WebtoonReader`, `ContinuousHorizontalReader`) and forward it to each `PageSelector` call. Note `WebtoonReader` currently has no grid params — only `seedColor` is added there. |
| `ui/reader/ReaderScreenContent.kt` | Add `seedColor: Color` param (default = `MaterialTheme.colorScheme.primary` for previews); thread through private `LoadedReader` to all four pagers. **No** `CoverPaletteCache` here — seed is resolved upstream so this stays pure. |
| `ui/reader/ReaderScreen.kt` | Resolve `seedColor` via `rememberCoverSeedColor(coverThumbPath, viewModel.paletteCache)` + `clampSeed`; pass the `Color` into `ReaderScreenContent`. |
| `ui/reader/ReaderViewModel.kt` | Inject `CoverPaletteCache` (`@Singleton`) and expose it as `val paletteCache` (mirrors `LibraryViewModel`). Only DI change in the reader graph. |
| `ui/designsystem/CoverSeedColor.kt` | Add `clampSeed(Color): Color` if absent (§6): blend-to-canvas + ≥4.5:1-on-black + de-neon. |
| `res/values/strings.xml` | New strings (see below). |
| `res/values/dimens.xml` (or token file) | Optional: tracker dp tokens if the project centralizes dimens; otherwise inline `.dp` per existing reader style. |

### New strings
- `reader_pages_left` → `"%1$d left"` (pill)
- `reader_page_of_total` → `"of %1$d"` (scrub card subtitle)
- `reader_pages_open` → content description for the grid icon (reuse `reader_page_grid_open` if apt)
- **Numerals row:** the "357 / 533" run uses two sizes (24sp current, 13sp "/ total"), so it can't
  come from the single `reader_page_indicator` format string — build it as an `AnnotatedString` with
  two spans, or add `reader_page_slash_total` → `"/ %1$d"` for the trailing run. Keep
  `reader_page_indicator` (`"%1$d / %2$d"`) for the top bar, which stays single-size.

---

## 8. Sibling surfaces that reuse the same fill (consistency)

Same cover-seeded fill + tabular numerals, in thinner read-only form. **Follow-up, not blocking:**

- **Pages thumbnail sheet (Screen D, `ExpandedGrid`):** current page cell gets a `2.5.dp` **seed**
  ring + a small **"NOW"** label (today it's a 2dp `primary` border). Low-cost, do it with the bar.
- **Series detail / library resume hero:** `3.dp` seed rail + `"p. 357 / 533 · 176 left · 67%"`
  label. Orange is the **button** only.
- **Continue-reading covers:** `3.dp` seed sliver on the cover bottom = quick % read — this is the
  existing `CoverProgress.kt`; switch its default `color` to the per-cover seed at call sites.

---

## 9. Design tokens (final, from handoff)

**Colors** — Canvas `#0B0C0F` · Reader bg `#000000` · text primary `#F2F3F5` / secondary `#A8ADB7`
/ tertiary `#6B7079` · chrome accent (fixed) `#FF6B35` (**never** the fill) · rail base
`#FFFFFF @ 14%` · ticks `#FFFFFF @ 20%` · **seed** = per-cover, clamped (mock value `#C49BE0`; other
samples `#E8A07A`, `#D9B36B`, `#7FC9C0`) · pill bg = seed @ 12%.

**Type** — Bricolage Grotesque (700 current page, 500 "/ total"), `tabularNums` always.
Sizes: current 24sp · "/ total" 13sp · pill 12sp · card big num 20sp · "of N" 10sp.

**Dimensions** — rail 2dp (3dp active) · playhead 14dp · playhead border 2.5dp · tick 1×7dp ·
pill radius 999dp · card radius 12dp · touch target ≥48dp · padding 16/20/20dp · numerals→track gap
10dp · card offset 30dp above track.

**Motion** — 120ms / `FastOutSlowInEasing` for all transitions; 0ms when reduced-motion is on.

---

## 10. Build order & verification

Per CLAUDE.md, build + verify after each layer:

1. **Tokens/strings** → add strings; confirm `assembleDebug`.
2. **`PageTracker` (LTR only), static** → resting + numerals + pill + grid icon. Preview-driven.
3. **Scrub gesture + card** → drag with 48dp hit-pad, commit-on-release, motion specs.
4. **RTL + continuous-horizontal + webtoon vertical rail** → three rail behaviors (§5); confirm
   `ContinuousHorizontal` stays horizontal/x and honors RTL, only webtoon goes vertical/y.
5. **Seed wiring** → inject `CoverPaletteCache` into `ReaderViewModel`; resolve + **`clampSeed`** in
   `ReaderScreen` (build `clampSeed` now if the design-language guardrail is still absent); thread the
   `Color` down; orange-stays-chrome check.
6. **Swap into `PageSelector.CollapsedSlider`** → all four modes; `ExpandedGrid` "NOW" ring.
7. **Reduced-motion** → snap path verified.

**Quality gate:** `ktlintFormat`/`ktlintCheck` clean · `assembleDebug` green · `test` green ·
testable `PageTrackerContent` exists · no hardcoded strings · ≥48dp targets · ≥4.5:1 seed contrast.

---

## 11. Open decisions / flags

- **Playhead shape:** circle (README) vs caret (raw Direction-02). **Locked: circle** for grab-ability.
- **Volume ticks data source:** needs per-issue first-page fractions. If `ComicInfo.xml` chapter
  spans aren't yet modeled, ship ticks **off** (single-issue) and wire later — don't fake even spacing
  in production.
- **`CoverPaletteCache` reach into reader:** **decided** — inject the `@Singleton` into
  `ReaderViewModel` and resolve in `ReaderScreen` (§6). Today the reader graph doesn't inject it; this
  is the only DI change. Accent-fallback still covers the pre-resolve frame and cover-less opens.
- **`clampSeed` is a build dependency, not optional:** it gates the ≥4.5:1 contrast quality check and
  does not exist yet (§6). Either it lands with the design-language guardrail first, or it ships inside
  this feature.
- **Dead `ReaderBottomBar`:** not touched here; safe to delete in a separate cleanup once `PageTracker`
  lands (only its own preview references it).
- **Commit-on-release** is a behavior change vs today's commit-on-every-value — intended (protects
  decode), but verify resume/seek still feels responsive.