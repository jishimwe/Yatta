---
type: design
feature: reader-engine
status: in-progress
tags:
  - type/design
  - status/in-progress
  - feature/reader-engine
---

# Reader Engine — Design

Tracks what was **actually** built per sub-milestone (see [[reader-engine-plan]] for the plan).
Phase 1 ships in 1a-i → 1a-ii → 1b → 1c; this doc grows as each lands.

## Sub-milestone 1a-i — Engine core (complete)

### Overview

The format-agnostic reading engine: one `ComicSource` contract, file-backed CBZ and folder sources,
a disk page-extraction cache, a memory budget, and pure-JVM EXIF/dimension readers — all proven by
unit tests against a generated corpus, **with no UI and no Robolectric**. `assembleDebug`, `ktlintCheck`,
and `test` are green.

### What was built

**Contract & models** (`reader/`, `model/`)
- `reader/ComicSource.kt`: `ComicSource` (`pageCount`, `openPage`, `prefetch`, `metadata`, `close`),
  plus `PageResult` (`Image` | `Failed`) and `PageError` (`MissingEntry`/`Corrupt`/`OverBudget`/`Unsupported`).
- `model/PageImage.kt`: telephoto `SubSamplingImageSource` + `intrinsicSize` (`IntSize?`) + `ExifOrientation`.
- `model/ComicMetadata.kt`, `model/ReadingMode.kt`, `model/ReadingDirection.kt`, `model/FitMode.kt`,
  `model/ExifOrientation.kt`.

**Decode pipeline** (`reader/decode/`)
- `PageExtractionCache.kt`: bounded LRU disk cache keyed by `(comicId, pageIndex)`; atomic temp→rename
  extraction, per-key de-dup lock, injectable recency clock (for deterministic tests).
- `MemoryBudget.kt`: pure `computeMemoryBudget(displayW, displayH, heapClassMb)` → page dimension +
  disk-cache budget; `MAX_SAFE_PAGE_EDGE_PX` giant-page safety net.
- `ExifOrientationReader.kt`: self-contained JPEG EXIF `Orientation` reader (no `androidx.exifinterface`).
- `ImageHeaderReader.kt`: JPEG/PNG/GIF/WebP dimension reader (intrinsic size + giant-page detection).
- `SubSamplingSourceFactory.kt`: the single telephoto-coupled seam; `FileSubSamplingSourceFactory`
  builds a file source via okio.

**Sources** (`reader/source/`)
- `ZipComicSource.kt`: Commons Compress `ZipFile` over a `SeekableChannelOpener`'s channel; natural-sorted
  image entries; one-entry extraction; held open until `close()`.
- `FolderComicSource.kt`: image children from a `FolderPageProvider`, natural-sorted, copied to cache.
- `ContentResolverFolderProvider.kt`: prod folder enumeration via one `ContentResolver` tree query.
- `ImageEntries.kt` (image-extension filter + `NaturalOrderComparator`), `PageResolution.kt` (shared
  extract→size/over-budget→EXIF→`PageImage` tail), `SeekableChannelOpener`, `FolderPageProvider`.

**Factory & DI**
- `reader/ComicSourceFactory.kt` + `reader/ComicInput.kt`: picks source by `ComicInput`
  (`Archive`/`Folder`), wires the SAF PFD channel (`ParcelFileDescriptor.AutoCloseInputStream`) and the
  `comicIdFor(uri)` SHA-256 identity; PDF throws `UnsupportedComicFormatException` until 1b.
- `di/ReaderModule.kt` + `di/Dispatchers.kt`: dispatchers, the cache (sized from display + heap class),
  and the source factory.

**Tests** (8 files, all green): header/EXIF/natural-order/cache/budget + `ZipComicSource` and
`FolderComicSource` against generated fixtures (out-of-order names, non-images, EXIF-rotated JPEG, giant
page → `OverBudget`, missing index → `MissingEntry`, unreadable page → `Corrupt`). `Fixtures.kt` builds
valid image headers and CBZ archives in pure JVM.

### Design decisions

- **Testability seams keep the engine Android-free.** `SeekableChannelOpener`, `FolderPageProvider`,
  and `SubSamplingSourceFactory` isolate every Android/telephoto touch, so sources run as plain JVM
  unit tests (telephoto's `SubSamplingImageSource` is mocked via MockK). This is what lets the 1a-i
  gate be proven without Robolectric.
- **`PageResult.Failed` over exceptions** (per the reviewed plan): broken/missing/over-budget pages
  degrade to an error result; the comic stays open and pageable. Open-level failures throw (factory).
- **Giant-page safety net is an absolute edge cap** (`MAX_SAFE_PAGE_EDGE_PX = 16384`), not a
  display-relative one — normal large BD scans still tile; only pathological dimensions fail.
- **`ImageHeaderReader` does double duty**: intrinsic size (for later smart-fit) and giant-page
  detection, both pure-JVM.
- **EXIF carried, not baked**: orientation rides on `PageImage` for display-time transform, because
  telephoto's tiling path does not auto-orient.

### Known gaps (resolved in later sub-milestones / phases)

- `intrinsicSize` is `null` for AVIF (no pure-JVM header parser yet); telephoto still tiles it. AVIF
  giant-page detection is therefore skipped — acceptable until the AVIF tiling test (task 1b).
- Folder cache keys ignore mid-session content changes (full invalidation lands with the Phase 2 library).
- Folder enumeration is top-level only (no nested-folder recursion).
- The `KT-73255` annotation-target friction was resolved by pinning Hilt qualifiers with `@param:`.

## Sub-milestone 1a-ii — Minimal paged reader UI (next)

Not yet started.
