---
type: plan
feature: page-thumbnails
status: planned
tags:
  - type/plan
  - status/planned
  - feature/page-thumbnails
---

# Page Thumbnails — Fix Plan (v2)

The first pass ([[page-thumbnails-design]]) gave the page-selector grid its own downscaled JPEG
**storage** but left the **source decode** unchanged: every thumbnail still forces a
full-resolution decode/extraction first. The grid still OOMs (PDF) and is slow/janky (blank cells)
on long, high-DPI comics. This plan removes the full-res step entirely by decoding thumbnails
straight from the source at small size.

## Diagnosis

Current flow (`ReaderViewModel.thumbnailFile` → `PageThumbnailStore.getOrCreate`):

```
thumbnailFile(index)
  → loadPage(index) → ComicSource.openPage(index)   // ⚠ FULL-RES decode/extract into reading cache
  → cache.fileFor(id, index)                         // full-res file
  → downscaleToJpeg(fullResFile → 256px JPEG)        // SECOND decode pass to shrink
```

Confirmed root causes, mapped to the observed symptoms:

**Still crashes / OOM**
1. **PDF renders a full-res bitmap per thumbnail.** `PdfComicSource.renderPageToFile`
   (`PdfComicSource.kt:96-112`) allocates an `ARGB_8888` bitmap sized to
   `MemoryBudget.maxPageDimensionPx` (~15–35 MB). `PageThumbnailStore` permits 4 concurrent
   generations, so a grid fling can hold ~4 full-res page bitmaps at once, on top of the active
   reader's renders/prefetch → heap exhaustion.
2. **The expanded grid has no height bound.** `PageSelector` is `align(BottomCenter)` in a
   `fillMaxSize` Box and wraps content (`SinglePager.kt:81-89`), so when expanded the
   `LazyVerticalGrid` fills the whole screen. With `GridCells.Adaptive(80.dp)` a tablet composes
   ~50–100 cells at once — that many concurrent thumbnail requests and resident Coil bitmaps.

**Slow / janky / blank cells**
3. **Full-res decode gates every thumbnail.** Generation is capped at 4 and each job must
   extract/render the full-res page *first*, then decode again to downscale. During a fling the
   other ~90+ visible cells sit as numbered placeholders ("blank cells").
4. **O(n) eviction per write.** `PageThumbnailStore.evictIfOverBudget` and the reading cache both
   call `sizeBytes()` = `listFiles()` + sum on *every* write (`PageThumbnailStore.kt:109-121`).
   Hundreds of full-directory scans during a fling = disk thrash = jank.
5. **Reading-cache pollution.** Source bytes come through `PageExtractionCache`, so scrolling the
   grid evicts the page being actively read (the v1 "never evicts reading pages" claim is false in
   practice — only thumbnail *storage* is separate, not the *source*).

## Scope

**Included:**
- A new `ComicSource.pageThumbnail(index, dest, targetPx)` contract method that writes a small JPEG
  straight from the source, never materializing a full-res file or bitmap. Implemented for
  `ZipComicSource`, `FolderComicSource`, `PdfComicSource`.
- A stream-based `downscaleStreamToJpeg` in `BitmapDownscaler.kt`; the existing file-based
  `downscaleToJpeg` delegates to it.
- Rewire `PageThumbnailStore` to a single `generate(dest)` closure and `ReaderViewModel.thumbnailFile`
  to call `source.pageThumbnail` instead of `loadPage` — reading cache untouched by thumbnails.
- Bound the expanded grid height (scrollable) so cell composition is capped.
- O(1) eviction in `PageThumbnailStore` via an in-memory running byte counter (full scan once at init).
- Fix `PageThumbnailCell` `produceState` keying to include comic identity (adjacent-volume reopen).
- Wire `PageThumbnailStore.evictComic` alongside the reading-cache invalidation path.

**Excluded:**
- Changing the full-res reading path (`loadPage`/`loadSpread`/telephoto/`SpreadCompositor`) — fidelity
  there is unchanged.
- Switching `CoverThumbnailExtractor` to the stream path (it works; one code change at a time).
- Pre-generating all thumbnails up front (stays lazy/on-demand).
- Reusing the library cover JPEG for page 0 (deferred nice-to-have).

## Approach

### 1. `ComicSource.pageThumbnail` (the contract change)

```kotlin
/**
 * Decode page [index] straight to a small JPEG at [dest], no wider than [targetPx]. Never
 * materializes a full-res file or bitmap. Returns true on success, false on any failure.
 * Independent of the reading [PageExtractionCache] — thumbnail traffic must not evict reading pages.
 */
suspend fun pageThumbnail(index: Int, dest: File, targetPx: Int = THUMB_TARGET_PX): Boolean
```

Per-source implementation:
- **ZIP** (`ZipComicSource`): `downscaleStreamToJpeg({ zip.getInputStream(entry) }, dest, targetPx)`.
  `ZipFile` gives a fresh seekable input stream per call, so the two-pass decode (bounds, then
  pixels) re-opens the stream rather than buffering.
- **Folder** (`FolderComicSource`): same, over the page file's `InputStream` from the content
  resolver / file provider.
- **PDF** (`PdfComicSource`): render **directly** into a small bitmap. Reuse `renderDimensions` with
  the cap set to `targetPx` (not `maxPageDimensionPx`), erase white, render under `renderLock`,
  compress JPEG to `dest`, recycle. This is the core OOM fix — no full-res allocation ever.

### 2. `downscaleStreamToJpeg` (shared util, `BitmapDownscaler.kt`)

```kotlin
fun downscaleStreamToJpeg(openStream: () -> InputStream, dest: File, targetPx: Int = THUMB_TARGET_PX): Boolean
```

Two-pass `BitmapFactory`: pass 1 `inJustDecodeBounds` on `openStream()` to read dimensions and
compute `inSampleSize`; pass 2 decodes pixels from a fresh `openStream()`; scale to `targetPx` wide;
compress JPEG; recycle. The existing `downscaleToJpeg(src, dest, …)` becomes a one-liner delegating
with `openStream = { src.inputStream() }` — `CoverThumbnailExtractor` is unaffected.

### 3. `PageThumbnailStore` — generate closure + O(1) eviction

- Replace the `downscale: (src, dest) -> Boolean` ctor param and the `getOrCreate(…, ensureSource)`
  closure with a single `generate: suspend (dest: File) -> Boolean`. The store still owns: cache-hit
  check, per-key mutex de-dup, `Semaphore` concurrency cap, temp→rename, LRU eviction.
- Track total bytes in an in-memory counter: scan `entries()` once in `init`; on a successful add,
  `counter += dest.length()`; in eviction, decrement as files are deleted. `evictIfOverBudget`
  checks the counter (cheap) and only walks the directory when actually over budget. Eliminates the
  O(n) `listFiles` per write. Guard the counter with the existing `evictionLock` / an `AtomicLong`.

### 4. `ReaderViewModel.thumbnailFile`

```kotlin
suspend fun thumbnailFile(index: Int): File? {
    val id = currentComicId ?: return null
    val src = source ?: return null
    return thumbnailStore.getOrCreate(id, index) { dest -> src.pageThumbnail(index, dest) }
}
```

No `loadPage`, no `PageExtractionCache` — pollution gone.

### 5. Bound the expanded grid + fix keying (`PageSelector.kt`)

- Constrain the `LazyVerticalGrid` to `heightIn(max = screenHeightDp * 0.45)` (still scrollable) so
  only a bounded set of cells composes at once → fewer concurrent requests and resident bitmaps.
- Thread a comic-identity key (e.g. a `comicKey: String` added to `ReaderUiState.Loaded`, sourced
  from `currentComicId`) down to `PageThumbnailCell` and key `produceState(comicKey, index)` so an
  in-place adjacent-volume reopen (`openAdjacent`) refreshes thumbnails instead of showing stale ones.

### 6. Wire `evictComic`

Call `thumbnailStore.evictComic(comicId)` wherever `PageExtractionCache.evictComic` runs (scan
invalidation when a comic's underlying file changes) so a changed file can't show stale thumbnails.

## Tasks

Build (`assembleDebug`) and `ktlintCheck` after each; `test` after the layers that have tests.

1. **Downscaler util** — add `downscaleStreamToJpeg`; make `downscaleToJpeg` delegate. Unit test the
   stream path (bounds + sample size + output) against a temp JPEG.
2. **Contract** — add `pageThumbnail` to `ComicSource`; implement in Zip/Folder/Pdf. PDF renders
   small (the OOM fix). Add a no-op/default-false to any test fakes.
3. **Store** — refactor `PageThumbnailStore` to the `generate(dest)` closure + running-byte-counter
   eviction. Update DI in `ReaderModule` (drop the `downscale` lambda wiring).
4. **VM rewire** — `thumbnailFile` calls `source.pageThumbnail`; drop the `loadPage`/`cache` path.
5. **UI** — grid `heightIn` cap; thread `comicKey` and fix `produceState` keying.
6. **Eviction wiring** — `thumbnailStore.evictComic` at the reading-cache invalidation site.
7. **Tests** — `PageThumbnailStoreTest`: generate-closure caching, O(1) counter accuracy after
   add/evict, concurrency cap, `evictComic`. `ReaderViewModelTest`: `thumbnailFile` returns the
   artifact and never touches `PageExtractionCache` (verify with a mock/spy). Source tests:
   `pageThumbnail` writes a small JPEG; PDF uses the small render path.

## Open questions

- **`pageThumbnail` writes a file vs. returns a Bitmap.** Plan writes a JPEG to `dest` (keeps Bitmap
  lifecycle inside each source, mirrors the store's temp→rename flow). Returning a `Bitmap` would
  centralize JPEG compression in the store but pushes recycle responsibility across the seam.
  Leaning **write-to-dest**; flag if you prefer the Bitmap seam.
- **Grid height fraction.** 0.45 of screen height as a starting point — tune during manual verify.
- **Counter vs. periodic rescan.** In-memory counter is O(1) but drifts if files are deleted out of
  band (only `clear`/`evictComic` do that, both in-process). Acceptable; rescan on `init` covers
  process restart.

## Verification

- `assembleDebug` + `ktlintCheck` clean after each task; `test` green incl. new cases.
- Manual: open a long (200+ page) high-DPI **PDF** on a tablet, open the grid, fling the full range
  repeatedly — no OOM, thumbnails fill promptly (no persistent blank cells), heap stays bounded
  (Memory Profiler: no sawtooth into the ceiling). Repeat for CBZ and folder sources, in single,
  spread, webtoon, and continuous modes.
- Confirm the active reading page stays sharp/zoomable after heavy grid scrolling (reading cache no
  longer evicted by thumbnails).
- Confirm an in-place next/previous volume open refreshes the grid thumbnails (no stale pages).
