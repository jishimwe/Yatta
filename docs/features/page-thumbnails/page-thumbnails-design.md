---
type: design
feature: page-thumbnails
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/page-thumbnails
---

# Page Thumbnails — Design

Fixes the OOM crash in the page-selector grid by replacing full-resolution page loads with a
dedicated downscaled thumbnail pipeline.

## What was built

### `reader/decode/BitmapDownscaler.kt`
Top-level `downscaleToJpeg(src, dest, targetPx)` function — the shared two-pass `BitmapFactory`
downscaler (read dimensions → compute `inSampleSize` → decode at reduced resolution → scale to
target → compress to JPEG). Extracted from `CoverThumbnailExtractor` so both cover thumbnails and
page thumbnails share one decode path. Constant `THUMB_TARGET_PX = 256`.

### `reader/decode/PageThumbnailStore`
Dedicated disk cache for per-page small-JPEG thumbnails, keyed `(comicId, pageIndex)`. Files live
under `<cacheDir>/page-thumbs/` as `<comicId>_<index>.jpg`. Separate from `PageExtractionCache`
so thumbnail traffic never evicts reading pages.

Key design properties:
- **Downscaler is injected** (`downscale: (File, File) -> Boolean`) — production wires
  `downscaleToJpeg`, tests stub with a byte-copy.
- **Concurrency cap** — `Semaphore(concurrencyLimit = 4)` limits simultaneous downscale jobs; a
  grid fling serialises work instead of launching dozens at once.
- **Per-key mutex** via `ConcurrentHashMap<String, Mutex>` — the same page is never downscaled
  twice concurrently.
- **LRU eviction** by `lastModified` + `evictIfOverBudget`, budget = 32 MB.
- **`evictComic(comicId)`** — call alongside `PageExtractionCache.evictComic` whenever a comic's
  underlying file changes (scan invalidation path, not yet wired — method exists for future use).

### `CoverThumbnailExtractor` (simplified)
The private `downscaleToJpeg` method was removed; `extractTo` now delegates to the shared
`downscaleToJpeg` top-level function.

### `di/ReaderModule` additions
- `providePageThumbnailStore` — `@Singleton PageThumbnailStore` with `root = <cacheDir>/page-thumbs`,
  `maxBytes = 32 MB`, and the real `downscaleToJpeg` wired as the downscaler lambda.

### `ReaderViewModel.thumbnailFile(index)`
Rewired from the old "ensure extraction → return full-res cache file" to:
```
thumbnailStore.getOrCreate(id, index) {
    if (loadPage(index) is Failed) null
    else cache.fileFor(id, index).takeIf { it.exists() }
}
```
The closure uses `loadPage` (which already runs extraction and populates `PageExtractionCache`) as
the source-bytes gate, then passes the reading-cache file to the store for downscaling. No second
archive read; `ComicSource` contract unchanged.

### `PageSelector.PageThumbnailCell` (Coil sizing)
`AsyncImage` now uses an `ImageRequest` with `size(THUMB_TARGET_PX)` (256 px) so Coil never
falls back to `Size.ORIGINAL` even in edge-case layout scenarios.

## Tests

- **`PageThumbnailStoreTest`** (10 cases): extracts once then caches, null on missing source,
  null on failed downscale, LRU eviction over budget, `evictComic` clears only that comic,
  concurrency cap respected, no temp files after success or failure, `sizeBytes` accuracy, `clear`.
- **`ReaderViewModelTest`** (3 new cases): `thumbnailFile` returns null when no source open;
  returns a file when reading cache has the page; returns null when `loadPage` fails.

## Trade-offs

- **Dedicated store vs. Coil-size-only**: chose the dedicated store (plan recommendation) to
  guarantee small decode regardless of Coil inference, keep reading pages un-evicted, and give
  thumbnails their own budget. Cost: one extra small JPEG per viewed page on disk — bounded and cheap.
- **`downscale` as constructor lambda**: makes `PageThumbnailStore` pure-JVM-testable without
  Android stubs; production DI passes the real `BitmapFactory`-based function.
