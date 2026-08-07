---
type: plan
feature: page-filters
status: superseded
tags:
  - type/plan
  - status/superseded
  - feature/page-filters
---

> **Superseded by [[phase5-remainder-plan]]** — see its §1 for the drift audit against this doc.
> 5b shipped from that plan's §4 on 2026-08-05; what was actually built is recorded in
> [[page-filters-design]]. Read that, not this.

# Page Filters — Reader Filter Pipeline: Plan

A real per-page filter pipeline for the reader. This was **sub-milestone 5b** of Phase 5 in
`docs/comic-reader-android-plan.md`; it is split out here as an independent feature. Filters are
GPU-composited **above** telephoto as Compose Modifiers — never baked into the extraction cache — so
there is **no cache bloat and no image re-encoding**, and toggling a filter never invalidates a page.

Sibling Phase-5 features: [[archive-formats-plan]], [[library-power-plan]], [[reader-power-plan]],
[[spen-annotation-plan]].

---

## Context

### What's already in place (leverage points)

- `PageExtractionCache` and `BitmapDownscaler` (from [[page-thumbnails-plan]]) supply the decoded /
  downscaled bitmaps the auto-crop analyser reads. **Nothing in the cache changes** for this feature.
- `ComicSettingsStore` (Preferences DataStore + per-comic key, with a global-default fallback) is the
  exact model for the new `FilterSettingsStore`.
- `PageImageSurface` (in `ReaderPage.kt`) is the single composable that draws `SubSamplingImage`; it
  is the one place the filter `Modifier.graphicsLayer { … }` is applied.
- `BlurEffect`, `RuntimeShader`, and `graphicsLayer` are all available at min SDK 34 with no new
  dependency (`BlurEffect` API 31+; AGSL `RuntimeShader` API 33+).

---

## Scope

**Included:**
- **`PageFilterSpec`** (data class in `model/`): grayscale (`Boolean`), sepia (`Boolean`), brightness
  (`Float` −1…1), contrast (`Float` −1…1), saturation (`Float` −1…1), denoise (`Float` 0…1 blur
  radius), sharpen (`Boolean`, AGSL), autoCrop (`Boolean`). Default = identity / off.
- **Color-matrix filters** (grayscale, sepia, brightness, contrast, saturation) composed into a
  **single** `ColorMatrix` → `ColorFilter.colorMatrix(...)` applied via
  `Modifier.graphicsLayer { colorFilter = ... }` on `PageImageSurface`. One combined GPU pass — no
  per-filter Modifier chain.
- **Denoise** via `Modifier.graphicsLayer { renderEffect = BlurEffect(radius, CLAMP) }`.
- **Sharpen** via a compile-once AGSL `RuntimeShader` (Laplacian unsharp-mask), held in a `@Singleton`
  so the ~50 ms AGSL compile happens at injection time, not in a hot path. Applied via
  `graphicsLayer { renderEffect = ... }` (chained after denoise when both are on).
- **Auto-crop**: a fast 128-px-wide bitmap scan at first page load finds the non-background content
  bounding box, stored as normalized `CropBounds(l, t, r, b)` in an in-memory `LruCache` keyed by
  `"${comicId}_${pageIndex}"`; applied via telephoto's `alignment` + a cropped `contentScale`.
  Recomputed on next open (not persisted).
- **`FilterSettingsStore`**: Preferences DataStore (file `filter_settings`), **global defaults
  (`ALL_COMICS` key) + per-comic overrides**; `load()` falls back to global when no per-comic override
  exists. Interface + `DataStoreFilterSettingsStore` impl; bound in `ReaderModule`.
- **`ReaderUiState.Loaded`** gains `filterSpec: PageFilterSpec`; `ReaderEvent.SetFilter(spec)` updates
  it and persists via `FilterSettingsStore`.
- **Filter sheet** (`ModalBottomSheet`) opened from a filter icon in the reader chrome top bar:
  sliders for brightness/contrast/saturation/denoise, toggles for grayscale/sepia/sharpen/autoCrop, a
  reset button. Dismiss saves.

**Excluded:**
- **De-moiré filter**: needs frequency analysis beyond what AGSL expresses cheaply. Deferred.
- **Baking filters into the extraction cache**: re-encoding is lossy and bloats the cache. All filters
  are post-process Modifiers — no cache invalidation on filter change.
- **Per-series filter overrides**: per-comic-over-global is the right v1 granularity (Open questions Q1).

---

## Architecture

### Filter layer (no cache impact)

Filters apply **above telephoto** as a `Modifier.graphicsLayer` on `PageImageSurface` — they are
viewport transforms on the rendered image, not mutations of the decoded source.

```
PageImageSurface (in ReaderPage.kt)
  └─ Modifier.graphicsLayer {
       colorFilter  = filterSpec.toColorFilter()    // single combined ColorMatrix
       renderEffect = filterSpec.toRenderEffect()    // BlurEffect + optional RuntimeShader chain
     }
     └─ SubSamplingImage(state, source, ...)
```

`PageFilterSpec.toColorFilter()` multiplies brightness, contrast, saturation, grayscale, and sepia
into one `ColorMatrix` (standard luminance weights for grayscale; sepia = grayscale + warm tint;
contrast = scale about 0.5; brightness = offset; saturation = lerp grayscale↔identity). Combining them
avoids multiple GPU passes.

`PageFilterSpec.toRenderEffect()` chains: denoise > 0 → `BlurEffect(radius × 6f, CLAMP)`; sharpen →
chain with the singleton AGSL `RuntimeShader`; neither → `null`.

### Auto-crop analysis

On the first `openPage()` with `filterSpec.autoCrop = true`, run a `BitmapDownscaler`-scaled analysis
(128 px wide for speed) for the content bounding box (min/max non-background row/column; threshold
luminance > 0.98 = white, < 0.02 = black). Store as `CropBounds` in an in-memory
`LruCache<String, CropBounds>` keyed `"${comicId}_${pageIndex}"`; apply via telephoto `alignment` +
content-area inset. Bounds are cheap to recompute, so the cache is not persisted.

---

## Tasks

Follows the [[process]] incremental-layer pattern.

**1 — Model + store**
1. Add `model/PageFilterSpec.kt` (all fields, default = identity/off).
2. Implement `FilterSettingsStore` + `DataStoreFilterSettingsStore` (file `filter_settings`; read
   global + per-comic; fall through per-comic → global). Bind in `ReaderModule`. `assembleDebug`.

**2 — ColorMatrix + RenderEffect**
3. `PageFilterSpec.toColorFilter(): ColorFilter?` (pure: grayscale, sepia, brightness, contrast,
   saturation combined into one `ColorMatrix`). Unit tests for known matrix values.
4. `PageFilterSpec.toRenderEffect(): RenderEffect?` (denoise = `BlurEffect`; sharpen = compile-once
   `RuntimeShader` + chain; neither = null). Compile the AGSL shader once at module init.
5. Apply both in `PageImageSurface` via `Modifier.graphicsLayer`. Verify in-app: enable grayscale →
   page renders grayscale, no cache eviction. `assembleDebug`.

**3 — Auto-crop**
6. Implement `CropBoundsAnalyzer.kt` (pure): 128-px `Bitmap` → normalized `CropBounds`. Pure unit test
   (centred black rectangle on white → bounds match the rectangle).
7. Wire into `ReaderPage.kt`: when `autoCrop = true`, analyze after first page load; cache in
   `LruCache<String, CropBounds>(pageCount)`; apply via telephoto alignment + content inset.
   `assembleDebug`.

**4 — Filter sheet UI + ViewModel wiring**
8. `ReaderUiState.Loaded` gains `filterSpec`; `ReaderEvent.SetFilter(spec)` updates + persists; load on
   open from `FilterSettingsStore`. ViewModel state tests (Turbine).
9. `FilterSheet` composable (bottom sheet): sliders + toggle rows + reset; opens via a filter icon in
   `ReaderChrome`. `assembleDebug`.
10. `ktlintCheck` + `test` clean.

---

## Dependencies

None new. `BlurEffect`, `RuntimeShader`, and `graphicsLayer` are Compose APIs available at min SDK 34.
No Room change; `FilterSettingsStore` is a new DataStore file only.

---

## Open questions

1. **Filter persistence granularity**: global defaults + per-comic overrides is the plan. Should a
   per-series level also exist (e.g. "all Dorohedoro issues use grayscale")? Adds complexity; can layer
   in later. Confirm global + per-comic is sufficient for v1.

---

## Verification

`ktlintCheck` + `test` clean at the feature boundary.

- **Unit**: `toColorFilter()` — grayscale produces a luminance-correct matrix (R/G/B equal the luma
  formula); sepia adds the correct warm tint; brightness ±1 reaches white/black; contrast test;
  saturation −1 equals grayscale. `CropBoundsAnalyzer` on a known bitmap. `FilterSettingsStore`
  round-trip (write → read → same spec). ViewModel: `SetFilter` updates state + persists.
- **Manual**: enable grayscale → all pages grayscale, no stutter; re-opening the same page without a
  filter change is instant (no cache eviction); auto-crop removes white borders on a known scan;
  sharpen increases perceived crispness on a low-DPI scan.
- **Regression**: unfiltered reading (CBZ / PDF / folder) renders identically to before.
