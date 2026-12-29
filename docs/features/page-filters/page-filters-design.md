---
type: design
feature: page-filters
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/page-filters
---

# Page Filters (Phase 5b) — Design

## Overview

Phase 5b of [[phase5-remainder-plan]] (§4): per-page rendering adjustments in the reader —
grayscale, sepia, brightness, contrast, saturation, denoise, sharpen — plus **auto-crop**, which
trims a scan's white/black margins. Settings persist per comic with a global default underneath.

**No schema change, no new dependency, no cache impact**, exactly as the plan scoped it. The L4
cut line (auto-crop is spike-gated and droppable) **was not taken** — the spike passed, so
`PageFilterSpec.autoCrop` shipped.

The one thing to carry away: **the filters split across two entirely different rendering paths**,
and which path a field takes is not a style preference — it is the difference between a full-page
offscreen buffer and none, and between a sharp page and a magnified one.

> The **panel** these controls live in is documented separately in
> [[reader-display-panel-design]] — its §"The filter panel, same pass" covers the row anatomy,
> the centre-origin bipolar rails and the hand-rolled slider. This doc is the engine underneath.

## Three paths, not one

| Field | Path | Why |
|---|---|---|
| grayscale, sepia, brightness, contrast, saturation | `SubSamplingImage(colorFilter = …)` | Per **tile**, at draw time. No offscreen buffer, and it survives zoom because every tile gets it at every scale. |
| denoise, sharpen | conditional `Modifier.graphicsLayer { renderEffect = … }` | A `RenderEffect` is inherently a layer operation; there is no per-tile equivalent. |
| autoCrop | telephoto's `contentScale` + `contentAlignment` | Not a draw effect at all — it changes what telephoto *decodes*. |

**Colour never goes through `graphicsLayer`.** `GraphicsLayerScope.colorFilter` is documented as
forcing an offscreen compositing layer for the whole layer, so routing grayscale through it would
buy a full-page buffer at viewport resolution (~2560 × 1600 on the Tab S11) to do something the
tile painter does for free. `SubSamplingImage`'s own `colorFilter` parameter reaches each tile's
`Painter.draw` directly.

**The `graphicsLayer` is conditional, not always-on.** `spatialFilterModifier` is plain `Modifier`
unless `needsRenderEffect()` — an always-attached layer costs a render node per page even at
identity. Together with `toColorFilter()` returning `null` for `PageFilterSpec.None`, this is what
makes the promise in `PageFilterSpec`'s KDoc true: **unfiltered reading is byte-identical to the
pre-5b path.** Nothing is attached, so nothing can regress.

**Spatial filters drop during scroll/fling (#80).** Inside `spatialFilterModifier`'s
`Modifier.graphicsLayer`, `renderEffect` is gated on
`PageFilterSpec.shouldApplyRenderEffect(isScrolling())`, fed by `pagerState.isScrollInProgress` /
`lazyListState.isScrollInProgress` across all four readers in `SinglePager.kt`. Reading
`isScrolling()` strictly inside the `graphicsLayer` lambda keeps scroll-state changes out of
composition and adds zero cost when `needsRenderEffect()` is `false`.

## The colour matrix

All five colour fields compose into **one** `ColorMatrix` (`model/PageFilterSpec.kt`), visually
applied saturation → sepia → contrast → brightness.

The subtlety that makes the code read backwards: `ColorMatrix.timesAssign` right-multiplies
(`this = this * other`), and in `(A * B)` applied to a colour, **B** runs first. So to get that
visual order the matrix is built by chaining in the *reverse* order — brightness, contrast, tone,
saturation — each step right-multiplying what is already there, ending at
`Mbrightness * Mcontrast * Mtone * Msaturation`. `toColorMatrixOrNull()` is `internal` purely so
tests can assert on real matrix cells instead of an opaque `ColorFilter`.

Details worth not rediscovering:

- **Rec.709 luma weights (0.213 / 0.715 / 0.072)**, because that is what Compose's own
  `setToSaturation` uses — not the older 0.299 / 0.587 / 0.114 set. `CropBoundsAnalyzer.isMargin`
  deliberately uses the same weights so "how bright is this pixel" means one thing across 5b.
- **`ColorMatrix`'s fifth column is a 0–255 offset, not 0–1.** Brightness is `b × 255`.
- **Contrast pivots about mid-grey**: scale `k = 1 + c` with offset `(1 − k) × 127.5`, so raising
  contrast does not also raise overall brightness.
- **grayscale and sepia both force `sat = 0`, overriding `saturation`.** Sepia is a warm tint over
  an already-desaturated base; letting a saturation slider fight it produces nothing meaningful.

## Sharpen: one shader, compiled once

`SHARPEN_AGSL` is a Laplacian unsharp mask — `edge = 4·centre − Σ4 neighbours`, then
`result = centre + edge × 0.5`, with neighbour coordinates `clamp`ed to the layer bounds so edge
pixels never sample outside the content.

`RuntimeShader`'s parse/compile step costs ~50 ms, which must never land in a draw pass, so the
compiled shader lives in a Hilt `@Singleton` (`SharpenShader`) and reaches the page through
**`LocalSharpenShader`** rather than a parameter threaded down `SinglePager`/`SpreadPager`/every
intermediate composable. It is `null` outside a reader (previews, tests) and denoise works without
it — only sharpen needs it.

The `size` uniform is re-set from `GraphicsLayerScope.size` **inside** the `graphicsLayer` block,
so a window resize re-uniforms the existing shader instead of rebuilding it. Denoise alone uses
Compose's `BlurEffect`; sharpen has no Compose wrapper, so the chained case drops to
`android.graphics.RenderEffect.createChainEffect` and converts back with `asComposeRenderEffect()`
once, at the end.

## Auto-crop — why the obvious approach is the wrong one

**The trap.** Neither `SubSamplingImage` nor `SubSamplingImageSource` exposes a crop region, so the
tempting move is `graphicsLayer { scaleX = 1/cropWidth; … }`. That magnifies tiles telephoto has
**already decoded at the un-cropped scale** — a blurry page. CLAUDE.md's "never nearest-neighbour
scale; fidelity is the product" makes that a non-starter, not a trade-off.

**What shipped instead.** `ContentScale` and `Alignment` are both interfaces, so 5b implements them
(`ui/reader/CropTransform.kt`):

- **`CroppedContentScale`** delegates to the wrapped scale with the *crop box's* size as the
  source. The returned factor still applies to the whole page, so the page overflows the viewport —
  **that overflow is the crop**. Wrapping `Fit` fits the crop box; wrapping `Crop` fills it, so the
  user's fit mode keeps its meaning.
- **`CropAlignment`** receives the scaled whole page, computes where the crop box sits inside it
  (`size × bounds`), aligns the *box* as the base alignment would, then shifts back by the box's
  offset within the page. The page moves; the box lands.

This works because of four facts verified against telephoto 0.19.0's sources, recorded in full in
`CropTransform.kt`'s header comment: `baseZoomFactor` comes from `contentScale.computeScaleFactor`
and is allowed to exceed the viewport; `baseOffset` comes from `contentAlignment.align` and is
allowed to place content outside it; `SubSamplingImageState` drives its **tile grid** from that
transformation, so a larger base zoom means a *smaller* sample size — **tiles decode at the cropped
resolution, which is the entire point**; and telephoto's pan clamp
(`Rect.calculateTopLeftToOverlapWith`) coerces oversized content to cover the viewport, an
invariant a crop box satisfies by construction, so the clamp never fights the crop back to centre.

Both properties are reassigned on **every** composition, not only when a crop is present:
`zoomableState` outlives `cropBounds` reverting to `Full`, so a page that got a box followed by one
that wants none must reset cleanly.

### Detecting the box

`analyzeCropBounds(pixels, width, height)` is **pure** — raw ARGB in, `CropBounds` out — so the
thresholds and box maths are JVM-testable with no Robolectric and no device. `cropBoundsOf(File)`
is the thin Android half that decodes small and calls it.

Analysis runs at **128 px wide** (`CROP_ANALYSIS_TARGET_PX`); margin detection needs no detail, and
this is two orders of magnitude less work than the full page. White margin is luma ≥ 0.98, black
≤ 0.02 — both, because scanner margins come in either depending on whether the platen lid was open.

Two guards, both load-bearing:

- **`CONTENT_TOLERANCE = 0.02`** — a row/column needs 2 % non-margin pixels to count as content.
  Not zero: scans carry dust, JPEG ringing and rebinding marks, and one stray dark pixel would
  otherwise anchor the crop to the full page and silently disable the feature on exactly the
  scruffy scans it exists for. At 128 px that is 3+ pixels, so dust is ignored while a hairline
  rule (spanning ~128) clears it by two orders of magnitude. **An earlier 0.5 % floor was too weak
  to do anything** — it worked out to 0.64 px, so a single speck still passed.
- **`MIN_KEPT_AREA = 0.25`** — reject a box keeping less than a quarter of the page. A near-blank
  page or a full-bleed dark panel yields a technically-correct but useless box, and blowing it up
  looks like a bug.

Every failure mode returns `CropBounds.Full`: empty buffer, all-margin page, implausible box,
undecodable file. **Auto-crop degrades to no crop, never to an error.**

Boxes cache in a plain `mutableMapOf<Int, CropBounds>` on the ViewModel — a deliberate deviation
from the `LruCache` the plan sketched. It is cleared on every `open()`, so it is already bounded by
one comic's page count, each entry is four floats, and an eviction policy would cost more than it
saves. Never persisted; re-deriving is one 128 px decode.

## Persistence

`data/FilterSettingsStore.kt` mirrors `AppSettingsStore`'s **constructor-injected**
`DataStore<Preferences>` idiom (D8) rather than `ComicSettingsStore`'s `Context.preferencesDataStore`
delegate — testability. It needs the new `@FilterSettings` qualifier because `AppSettingsModule`
already provides an unqualified `DataStore<Preferences>`, and a second unqualified binding is a
duplicate-binding compile error.

`load(comicId)` falls through **per-comic → global → `None`**; `save(comicId = null, …)` writes the
global default. Each scope carries a **`"set"` sentinel key**, because without one "never saved"
and "saved as all-defaults" both read back as every key missing — and those must stay
distinguishable for the fall-through to be correct. `resolveFilterSpec`/`specFor` are `internal`
and pure over a plain `Preferences`, so the round-trip tests need no file I/O.

**Writes are debounced 400 ms** (`FILTER_SAVE_DEBOUNCE_MS`) — sliders emit continuously and a write
per frame is a write storm. State updates immediately (sliders must feel live); only the value
still standing after 400 ms of silence is saved.

The shape of that debounce carries a real bug fix. `pendingFilterSave` is a
`MutableStateFlow<PageFilterSpec?>` whose `null` means "nothing pending for the current comic", and
**`open()` sets it on every (re)open**. That null is itself an emission, so it resets `debounce`'s
timer — which is what stops a still-debouncing edit from the comic you just left from firing after
the switch and landing under the **new** comic's id. Using `filterNotNull()` upstream of `debounce`
would swallow the emission without resetting the timer, reintroducing exactly that stale write.
`a filter edit still debouncing for the old comic is dropped on switching comics` pins it down.

`SaveFilterAsDefault` bypasses the debounce entirely — a discrete button press has nothing to
coalesce — and writes only the global key, leaving this comic's own entry untouched.

## Deviations from the plan

| Plan (§4) | Shipped | Why |
|---|---|---|
| Entry point: a "Filters…" row in `ReaderTopBar`'s overflow `DropdownMenu` | A circle in the **Display panel**, one level down | The overflow dropdown was deleted outright by the display-panel work in the same session (`ac13990`); see [[reader-display-panel-design]]. |
| `FilterSheet` on `YattaActionSheet(title = …)`, sliders + toggle rows + reset | `PageFilterSection`/`PageFilterPanel`, no title, hand-rolled `PageFilterSlider`, `GlassToggleChip` row | Same anatomy pass as the parent panel — a custom Material `Slider` track/thumb needs `@ExperimentalMaterial3Api`, which **this codebase opts into nowhere**. |
| `toRenderEffect(size, sharpen)` | `buildRenderEffect(spec, size, sharpenShader)` | Takes the whole spec so denoise/sharpen/both chain in one place. |
| Crop cache: `LruCache` keyed `"$comicId:$pageIndex"` | Plain map keyed by index, cleared on `open()` | See above. |
| Auto-crop may be cut (L4) | Shipped | Spike passed. |

## Verification

`ktlintCheck` / `assembleDebug` / `test` / `verifyRoborazzi` green.

**Unit (42 tests across five new suites):** `PageFilterSpecTest` (14) asserts real matrix cells
against the Rec.709 weights, the identity-⇒-`null` contract, and the `shouldApplyRenderEffect`
scroll-state gate; `FilterSettingsStoreTest` (6) covers the fall-through and the `"set"` sentinel;
`CropBoundsAnalyzerTest` (9) includes *a speck of dust in the margin does not anchor the crop* and
the `MIN_KEPT_AREA` rejection; `CropTransformTest` (7) covers the scale/alignment maths **and**
telephoto's clamp range; `PageFilterFormatTest` (6) covers the readout. Plus 8 filter tests in
`ReaderViewModelTest` (debounce, reset, cross-comic drop).

**Macrobenchmark (Tab S11 Ultra, `SM-X930`, 1848 × 2960 @ 120 Hz, `8.33 ms` budget):**
`PageFilterFlingBenchmark` in `:baselineprofile` (`CompilationMode.Full()`, 5 iterations per case,
`denoise ≈ 0.75` + `sharpen = true` vs. `PageFilterSpec.None`). Single-page missed 120 Hz frames
dropped from **42.9% (1,208/2,813)** to **5.4% (151/2,801)** after adding the scroll-state gate
(overrun P50 `-0.75 → -5.15 ms`, P90 `+4.53 → -2.17 ms`, matching unfiltered baseline at **7.1%**).
In Webtoon, clean iterations hit `0–2` missed frames at `2.82–3.26 ms` median CPU (matching
baseline `3.15–3.24 ms`), with two bimodal `~8.4 ms` plateau iterations appearing both before and
after the gate (and in single-page baseline before the gate).

**Roborazzi:** `PageFilterSectionKt.PageFilterSectionPreview.W420dp`. The old
`FilterSheet` golden was dropped as orphaned in `2469a58` when the sheet became a section.

**Device (Tab S11 Ultra):** covered by the display-panel pass —
see [[reader-display-panel-design]] §Verification.

## Known gaps

- **~~The §4.2 perf risk was never measured under a profiler~~ — closed 2026-12-29 (#80):** Measured
  via `PageFilterFlingBenchmark` on the Tab S11 Ultra (`SM-X930`, 1848 × 2960 @ 120 Hz,
  `benchmarkRelease`, 5 iterations per case, `denoise ≈ 0.75` + `sharpen = true` vs. `None`).
  Un-gated single-page flings missed **42.9%** of 120 Hz frames (`+4.53 ms` P90 overrun, `+9.21 ms`
  P99), so the §4.2 scroll-state fallback gate (`shouldApplyRenderEffect(isScrolling())`) was built.
  Re-measuring dropped single-page misses to **5.4%** (`-5.15 ms` P50 / `-2.17 ms` P90 overrun),
  matching unfiltered baseline (**7.1%**); clean Webtoon iterations dropped to `0–2` missed frames
  at `2.82–3.26 ms` median CPU (matching baseline `3.15–3.24 ms`). Colour-matrix and auto-crop carry
  no such risk.
- **Auto-crop analysis is synchronous per page on first view** — *no issue: accepted cost.* One
  128 px decode off the main thread via `produceState`, cached thereafter, not prefetched alongside
  the page prefetcher. Fold it into the prefetcher only if #80's profiling shows it mattering.
- `ReaderViewModel.kt` and `ReaderScreenContent.kt` are over the 300-line cap; 5b added to both.
  Pre-existing, and now tracked with the rest of the line-cap drift in **#69**.
