---
type: plan
feature: page-thumbnails
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/page-thumbnails
---

# Page Thumbnails — Plan

Fixes the OOM crash when the reader's expandable page selector
([[reader-immersion-design]]'s `PageSelector`) is opened on a long comic. The grid currently has no
thumbnail pipeline at all — it decodes **full-resolution** page files into 80×120dp cells — so a few
high-DPI scans exhaust the heap.

## Context

The expandable grid in `PageSelector.kt` (`PageThumbnailCell`) loads each cell like this:

```
produceState(index) → ReaderViewModel.thumbnailFile(index)
                     → loadPage(index) → ComicSource.openPage(index)   // extracts FULL-RES page
                     → cache.fileFor(id, index)                        // returns the full-res file
AsyncImage(model = fullResFile, Modifier.size(80.dp, 120.dp))          // Coil decodes full-res
```

Three compounding problems make this crash:

1. **Full-resolution decode for a thumbnail.** The grid hands Coil the raw page file (a 3000–5000px
   scan, 30–50 MB as `ARGB_8888`). Contrast `CoverThumbnailExtractor`, which deliberately two-pass
   `BitmapFactory`-downsamples page 0 to a 256px JPEG **before** display. The page grid skipped that
   step, violating the "never load a whole-page bitmap to paint something small" rule.

2. **Unbounded concurrency.** `produceState` launches one coroutine per cell with no cap. Fast-
   scrolling a 200+ page comic fires dozens of simultaneous `openPage` extractions *and* Coil
   full-res decodes; the transient peak blows the heap even though steady state would be fine.

3. **Reading-cache pollution + O(n) eviction churn.** `thumbnailFile` writes full-res pages into the
   **same** `PageExtractionCache` the active reader pages through, evicting pages the reader needs.
   Every extraction also triggers `evictIfOverBudget`, which does a full `listFiles()` + `sizeBytes()`
   directory scan (`PageExtractionCache.kt:143`) — O(n) disk I/O per thumbnail.

The fix: give the page grid its own **downscaled** thumbnail artifact, served from a dedicated cache,
with bounded concurrency — mirroring the proven `CoverThumbnailExtractor` pattern.

## Scope

**Included:**
- A `PageThumbnailStore` that produces and caches a small (~256px wide) JPEG per `(comicId, pageIndex)`,
  decoupled from the full-res reading `PageExtractionCache`.
- Rewire `ReaderViewModel.thumbnailFile(index)` to return the **downscaled** thumbnail file.
- Cap concurrent thumbnail generation (a small `Semaphore`) so scrolling can't fan out unbounded
  extraction/decode.
- Pin Coil to the target size in `PageThumbnailCell` so it never falls back to `Size.ORIGINAL`.
- Evict a comic's page thumbnails when its reading cache is invalidated, and on `close()`/eviction
  budget for the thumbnail store.

**Excluded:**
- Pre-generating all thumbnails up front (stays lazy/on-demand; only visible cells decode).
- Reusing the library cover JPEG for page 0 (nice-to-have; deferred — keep one code path).
- Any change to the full-res reading path (`loadPage`/`loadSpread`/telephoto) — fidelity there is
  unchanged.
- Webtoon/continuous strip thumbnails behaving differently — same per-page artifact for all modes.

## Approach

**Reuse the `CoverThumbnailExtractor` downscaling, generalized to any page index.** That class already
solves "extract one page → two-pass `BitmapFactory` downsample → small JPEG on disk" correctly; the
page grid needs exactly that for page *N* instead of only page 0.

Flow after the change:

```
PageThumbnailCell → thumbnailFile(index)
  → PageThumbnailStore.getOrCreate(comicId, index):
       if cached small JPEG exists → return it
       else: ensure source bytes via ComicSource.openPage(index)  // into the reading cache, once
             downscale(fullResCacheFile) → <thumbsDir>/pages/<comicId>_<index>.jpg
             return the small JPEG
AsyncImage(model = smallJpeg, size = ThumbPx)                      // Coil decodes ~256px, not 5000px
```

Why a **dedicated store** rather than just forcing Coil to a small `size` on the full-res file
(the lighter alternative): the dedicated artifact (a) guarantees a small decode regardless of Coil's
size inference, (b) keeps full-res reading pages from being evicted by thumbnail traffic, and (c) lets
the thumbnail cache have its own modest budget. It costs one extra small JPEG per viewed page on disk —
cheap and bounded. The store still leans on `openPage` for the *source bytes* (no second archive read
path), so the `ComicSource` contract is untouched.

**Concurrency cap.** Generation runs under a `Semaphore(permits = N)` (start N≈4) inside the store, so
a fling through the grid serializes decode work instead of launching it all at once. `produceState`
per cell stays — LazyVerticalGrid already only composes visible + a small overscan, and cancelled
cells cancel their `produceState` coroutine — but the semaphore bounds the worst case during fast
scroll.

**Coil sizing.** In `PageThumbnailCell`, build the request with an explicit `size(...)` (or a
`Modifier`-bounded constraint Coil can read) so it can never decode at `Size.ORIGINAL`. Keep
`ContentScale.Crop`.

## Tasks

1. **Generalize the downscaler.** Extract the two-pass `BitmapFactory` downscale in
   `CoverThumbnailExtractor.downscaleToJpeg` into a reusable function/util (or have the new store call
   `CoverThumbnailExtractor`'s logic) so both covers and page thumbnails share one decode path. Why:
   one tested downscale implementation, no fidelity drift.
2. **Add `PageThumbnailStore`** in `reader/decode/` (pure-JVM-testable like `PageExtractionCache`):
   `suspend fun getOrCreate(comicId, index, ensureSource): File?` — checks its own dir, else ensures
   the source page is extracted, downscales, writes `<pagesThumbsDir>/<comicId>_<index>.jpg`, returns
   it. Bounded by a max-bytes budget + LRU (reuse the `PageExtractionCache` eviction approach) and a
   `Semaphore` for generation. `evictComic(comicId)` mirrors the reading cache.
3. **DI.** Provide a `@PageThumbnailsDir File` (subdir of cache dir) and the store as a `@Singleton` in
   the existing cache/DI module; inject it into `ReaderViewModel`.
4. **Rewire `ReaderViewModel.thumbnailFile`** to delegate to `PageThumbnailStore.getOrCreate`, passing
   a closure that runs `loadPage(index)` to guarantee the source bytes exist. Return `null` on failure
   (unchanged contract for the cell's placeholder).
5. **Wire eviction.** When the reading cache is invalidated for a comic (`evictComic`), also evict its
   page thumbnails so a changed file can't show stale thumbnails.
6. **`PageThumbnailCell`** — set an explicit Coil request `size` matching the cell, keep the numeric
   placeholder while `file == null`. No visual change otherwise.
7. **Tests** — `PageThumbnailStoreTest` (temp dir): caches on second call, evicts over budget,
   `evictComic` clears only that comic, concurrency cap holds; `ReaderViewModelTest` — `thumbnailFile`
   returns the small artifact and `null` on a failed page.

## Open questions

- **Dedicated store vs. Coil-size-only (recommended: dedicated store).** The lighter fix is to keep
  serving full-res files but force `ImageRequest.size(thumbPx)` + a custom `ImageLoader` with a small
  memory cache and a decode dispatcher cap. It's less code but still pollutes the reading cache and
  trusts Coil's sizing. Recommendation: the dedicated store (Tasks above); confirm before I build.
- **Thumbnail target size.** 256px wide (matches `CoverThumbnailExtractor.THUMB_TARGET_PX`) vs. a
  smaller 160px tuned to the 80dp cell. 256px keeps one constant and looks crisp on hi-DPI tablets;
  leaning that way unless you prefer the smaller footprint.
- **Thumbnail cache budget.** Proposing a separate modest cap (e.g. 32–64 MB) distinct from the
  reading `PageExtractionCache` budget. Open to a number.

## Verification

- `assembleDebug` succeeds after each task; `ktlintCheck` clean.
- `test` passes, including the new `PageThumbnailStoreTest` and the `ReaderViewModel` thumbnail tests.
- Manual: open a long (200+ page), high-DPI CBZ on a tablet, open the page grid, and **fling** through
  the full range repeatedly — no crash, smooth thumbnails, heap stays bounded (watch Android Studio
  Memory Profiler — no sawtooth into the OOM ceiling). Repeat in spread, webtoon, and continuous modes.
- Confirm the active reading page stays sharp/zoomable after heavy grid scrolling (reading cache not
  evicted out from under it).
