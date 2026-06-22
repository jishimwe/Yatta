---
type: plan
feature: reader-engine
status: in-progress  # 1a-i ✓ 1a-ii ✓ 1b ✓ — next: 1c
tags:
  - type/plan
  - status/in-progress
  - feature/reader-engine
---

# Phase 1 — Reader Engine & Reading Surface — Plan

> The make-or-break milestone. Per `docs/comic-reader-android-plan.md` §6 (Phase 1) and §11:
> *fidelity must beat Mihon before anything else gets built.* This plan covers the `ComicSource`
> abstraction, the decode pipeline, and the tablet reading surface.

## Context

Phase 0 left a themed empty app (Compose + Hilt + Room + DataStore + WorkManager + Coil +
telephoto + adaptive wired, no features). Phase 1 builds the heart of the product: a single
`ComicSource` interface every format reads through, a decode pipeline tuned for rendering fidelity
(subsample → tile-zoom, off-thread, memory-capped), and a reader UI that opens a CBZ / folder / PDF
and reads it with sharp zoom, spreads, webtoon, and LTR/RTL — with **zero jank**.

Two product constraints dominate every decision here (from CLAUDE.md and the plan):
- **Fidelity is the product.** Never nearest-neighbor scale; never load a whole archive into memory;
  always subsample-then-tile; correct EXIF orientation.
- **Decode off the main thread.** Paging must never block on I/O or decode.

This is large, so delivery is split into **three independently buildable sub-milestones** (1a/1b/1c).
Each ends with a green `assembleDebug` + `test` and its own design doc.

## Scope

**Included (Phase 1):**
- `ComicSource` contract + `PageImage` / `ComicMetadata` models (the contract that later phases build on).
- `ZipComicSource` (CBZ), `FolderComicSource`, `PdfComicSource`.
- Decode pipeline: off-thread decode, **disk page-extraction cache** (LRU), subsampling via telephoto,
  high-quality downscale, prefetch ±2, memory caps derived from `WindowMetrics`, EXIF orientation.
- Reader UI (tablet): immersive full-bleed page, tap zones, pinch / double-tap zoom, page slider,
  fit modes (width / height / screen / smart), reading modes (single, two-page spread,
  continuous-vertical webtoon, continuous-horizontal), LTR & RTL.
- Resume position + per-comic reader settings (temporary DataStore-backed store — see Open questions).
- A **temporary file-open entry point** (`ACTION_OPEN_DOCUMENT` for a file, `ACTION_OPEN_DOCUMENT_TREE`
  for a folder) so a comic can be opened before the Phase 2 library exists.
- Unit tests for each `ComicSource` against a weird-file corpus; ViewModel state tests.

**Excluded (defer to the named phase):**
- SAF library scanning, Room library DB, cover/thumbnail grid, series grouping → **Phase 2**.
- Full `ComicInfo.xml` parsing and filename metadata heuristics → **Phase 2**. (Phase 1 reads only
  the minimum needed: page count, intrinsic page sizes, PDF page count/info.)
- ComicInfo-driven *automatic* LTR/RTL detection → **Phase 2**. Phase 1 ships the reader's LTR/RTL
  *capability* with a per-comic manual setting + a webtoon aspect-ratio heuristic.
- CBR / CB7 / CBT sources, page filters, bookmarks, S Pen → **Phase 5**.
- Shared-element cover→reader transition, page-curl animation, final visual polish → **Phase 3**
  (Phase 1 uses real design-system components but is not the motion-polish pass).
- Phone single-pane reader layout → **Phase 4** (Phase 1 targets the tablet; layouts stay in dp and
  must survive resize, but compact-width tuning is Phase 4).

## Approach

### The contract (decide once, here)

```kotlin
interface ComicSource {
    val pageCount: Int
    suspend fun openPage(index: Int): PageResult
    suspend fun prefetch(index: Int)          // warm the disk cache; no PageImage allocated
    suspend fun metadata(): ComicMetadata?
    suspend fun close()                        // release fds / pdfium handles
}

sealed interface PageResult {
    data class Image(val page: PageImage) : PageResult
    data class Failed(val index: Int, val reason: PageError) : PageResult   // broken/missing entry, over-budget giant page
}
```

**Why a per-page result, not a throw.** A single broken/missing entry or an over-budget giant page
(all present in the corpus) must **not** error the whole comic — the reader shows an error tile for
that page and keeps paging. `ReaderUiState.Error` is reserved for *open*-level failures (can't open
the source at all); per-page failures ride on `PageResult.Failed` and render a placeholder.
`prefetch(index)` is on the contract so the Phase 1c prefetcher warms `(comicId, pageIndex)` without
allocating a `PageImage` or conflating "I want pixels" with "warm the cache."

`PageImage` is the seam between the engine and telephoto. To keep the reader UI format-agnostic and
to honor "subsample-then-tile," `PageImage` exposes a **telephoto-ready subsampling source** plus the
metadata the UI needs to lay out before pixels arrive:

```kotlin
data class PageImage(
    val index: Int,
    val source: SubSamplingImageSource,   // telephoto source (file-backed or custom PDF tile source)
    val intrinsicSize: IntSize?,          // px, if known cheaply (for fit/aspect before decode)
    val orientation: ExifOrientation,     // applied during decode/display
)
```

**Why `SubSamplingImageSource` and not a `Bitmap`:** handing the UI a decoded bitmap forces a
whole-page decode and defeats tiling. telephoto's source is consumed lazily and tile-decoded, which
is the entire fidelity story. `SubSamplingImageSource` is no longer `sealed` in telephoto, so the
PDF path can be a *custom* implementation (see below) without rasterizing the full page.

`ComicMetadata` in Phase 1 is intentionally thin (page count, optional title/dimensions, optional
PDF document info). The rich `ComicInfo.xml` model lands in Phase 2; the field set is additive so it
won't break the contract.

### How each source feeds the pipeline

All three sources resolve a page to a **local cache `File`** (uniform, robust under memory pressure),
except PDF which gets a custom tile source. The reader never sees the difference.

**Canonical comic identity (decide once).** The disk page-cache key and the resume/settings store
must use the *same* identity. **Decision: the persisted comic URI** (the `content://` tree/document
URI we already hold a permission for), hashed to a filesystem-safe `comicId` for cache filenames.
This is the single key for `(comicId, pageIndex)` cache entries (below) and for the per-comic
settings store (task 22) — so resume and cache never disagree about what "this comic" is.

- **`ZipComicSource` (CBZ).** CBZ is a ZIP of ordered images. Under SAF a comic is a *content URI*,
  not a `File`, and we must **never** load the whole archive — so we need *random access to one entry
  at a time over a `ParcelFileDescriptor`*. `java.util.zip.ZipFile` needs a real path and can't do
  this. **Decision: use Apache Commons Compress `ZipFile` over a `SeekableByteChannel`** built from
  `FileInputStream(pfd.fileDescriptor).channel` (a seekable `FileChannel`). This pulls the Commons
  Compress dependency forward from Phase 5 — cheap and justified. On `openPage(i)`, extract that one
  entry's bytes to the disk page-cache and return a file-backed `SubSamplingImageSource`. Entry order
  is natural-sorted by name (handles `1, 2, 10` correctly), images only.
- **`FolderComicSource`.** A folder = an unpacked CBZ. Enumerate image children of the tree URI
  (fast `ContentResolver` query on the tree, **not** `DocumentFile`), natural-sort, each page is a
  document URI opened via PFD and copied into the page-cache (minor copy overhead, kept for a uniform
  file-backed path; revisit only if profiling says so).
- **`PdfComicSource`.** Render with **PdfiumAndroid (a maintained fork)** — sharper than stock
  `PdfRenderer`. **Phase 1c default: render each page to a resolution-capped bitmap** (cap derived
  from `WindowMetrics` × a zoom headroom factor), write to the page-cache as a lossless file, hand
  telephoto the file source. A **custom `SubSamplingImageSource` that tile-renders PDF regions on
  demand** is the higher-fidelity option (no full-page rasterization) and is noted as an in-phase
  upgrade if the capped-bitmap approach shows softness or memory pressure on large BD scans.

### Decode pipeline & caches

```
ComicSource.openPage(i)
  → PageExtractionCache (disk LRU)    : one page → one cache File (or custom PDF tile source)
  → SubSamplingImageSource            : telephoto tile-decodes lazily, high-quality downscale
  → DecodedTileCache (telephoto-managed, memory)
  → Prefetcher (±2 around current)    : warms the disk cache off-thread
  → Memory cap from WindowMetrics     : bound disk cache size + decode targets
```

- **Disk page-extraction cache**: bounded, LRU-evicted, in `cacheDir`; keyed by `(comicId, pageIndex)`.
  Survives memory pressure and lets telephoto do true tiling off a seekable file.
- **Memory caps**: compute a per-page pixel budget from `WindowMetrics` (display size × headroom), not
  the device's 12 GB — per-app heap is bounded and a single 4K double-page spread can still OOM.
- **Off-thread**: all extraction/decode on `Dispatchers.IO` / `Default`; `openPage` is `suspend`.
- **Prefetch**: a small coroutine that pre-extracts ±2 pages in reading-direction order.
- **EXIF**: read orientation from the entry bytes; apply as a **render-time display transform**, not
  baked into the cached file — `BitmapRegionDecoder` (telephoto's tiling path) does not auto-orient
  tiles, so orientation is carried on `PageImage` and applied by the display surface.

### Two rendering paths, one engine

- **Paged (single / spread / horizontal-continuous):** telephoto single-image (`ZoomableImage` /
  `SubSamplingImage`) per page, swiped via a pager. RTL reverses page order and swipe direction.
- **Spread = one zoom canvas, not two.** A double-page spread must pinch/pan as a *single* surface;
  two independent `ZoomableImage`s side-by-side would zoom/pan each half separately (broken). The
  spread pane composes the two adjacent `PageImage` sources into **one combined subsampling source**
  (a custom `SubSamplingImageSource` laying the two halves out left/right at a shared origin) so one
  gesture drives the whole spread. With a "cover/first page alone" toggle and odd-count gap handling.
  *Risk: this is the trickiest paged path — built in 1b (task 16) with its own test.*
- **Continuous-vertical (webtoon):** a `LazyColumn` of subsampled images so a long strip never loads
  every page. Pulls from the same `ComicSource`; same disk cache; prefetch tuned for scroll.
  *Known risk: vertical scroll vs. telephoto's vertical pan/zoom gesture conflict — the reason many
  webtoon readers use a single custom-rendered surface. Fallback if the LazyColumn approach fights
  the zoom gesture: a custom vertically-scrolling surface that owns both scroll and zoom. Decided in
  1b (task 17) against the corpus's long-strip sample.*

### Reader state (sealed, hoisted in `ReaderViewModel`)

```kotlin
sealed interface ReaderUiState {
    data object Loading : ReaderUiState
    data class Loaded(
        val pageCount: Int,
        val currentPage: Int,
        val readingMode: ReadingMode,        // Single | Spread | WebtoonVertical | ContinuousHorizontal
        val direction: ReadingDirection,     // Ltr | Rtl
        val fitMode: FitMode,                // Width | Height | Screen | Smart
        val chromeVisible: Boolean,
    ) : ReaderUiState
    data class Error(val message: String) : ReaderUiState
}
```

Events up via one `onEvent(ReaderEvent)`; state down via `StateFlow`. Resume position + per-comic
settings persisted on change and restored on open.

## Tasks

### Sub-milestone 1a-i — Engine core (no UI, proven by tests)

The highest correctness-risk surface (SAF random-access, EXIF, page ordering, OOM bounds), built and
verified **entirely by unit tests against the weird-file corpus** before any UI can mask a bug. The
seam matches the process layers (Layer 2) — nothing here depends on a composable.

**Layer 1 — deps/build**
1. Add to `libs.versions.toml`: Apache Commons Compress (ZIP random-access). *Verify exact
   latest-stable version + AGP 9 / Kotlin 2.2.10 / min SDK 34 compatibility via web search at
   implementation time* (candidate: `org.apache.commons:commons-compress`). (PdfiumAndroid is added
   later, in 1b, with the PDF source.) `assembleDebug`.
1b. **Verify AVIF tiling before committing to the bundled-decoder question.** telephoto tiles via
    Android `BitmapRegionDecoder`; confirm it *region-decodes* (not just full-decodes) AVIF on the
    target API — full AVIF decode existing since API 31 does **not** guarantee region support. If it
    can't tile AVIF, every AVIF page silently falls back to whole-page decode (fidelity story breaks
    for those pages) and we need a bundled Coil/region decoder. This also **reconciles the open
    contradiction**: `docs/dependencies.md` lists a bundled AVIF/JXL decoder for Phase 1, while the
    product plan §3 says native AVIF needs none. Note min SDK is **34** (> the API 31 AVIF-native
    threshold), so the `dependencies.md` "honor min SDK" rationale for AVIF is itself stale — AVIF
    *full* decode is always available; only *region/tile* decode is in question (this test). **JXL is
    separate**: it has no native decoder at any API level, so it needs a bundled decoder regardless of
    this test — decide its Phase 1 scope (Open question 5). Fix the doc to match both outcomes.

**Layer 2 — models + engine**
2. `reader/ComicSource.kt`: the interface above (incl. `PageResult`/`PageError` and `prefetch`).
   `model/PageImage.kt`, `model/ComicMetadata.kt`, `model/ReadingMode.kt`,
   `model/ReadingDirection.kt`, `model/FitMode.kt`, `ExifOrientation`.
3. `reader/decode/PageExtractionCache.kt`: bounded disk LRU keyed by `(comicId, pageIndex)`.
4. `reader/decode/MemoryBudget.kt`: per-page pixel budget as a **pure function** of display
   dimensions + heap class (passed in), so it's unit-testable without an Activity/Robolectric; the
   `WindowMetrics` read happens at the call site and feeds this function.
5. `reader/source/ZipComicSource.kt`: Commons Compress `ZipFile` over a PFD-backed
   `SeekableByteChannel`; natural-sorted image entries; one-entry extraction to cache; EXIF read.
6. `reader/source/FolderComicSource.kt`: tree-URI image enumeration via `ContentResolver`,
   natural sort, PFD copy to cache.
7. `reader/ComicSourceFactory.kt`: pick the source by format (zip / folder / pdf) behind Hilt.
8. `di/ReaderModule.kt`: provide the factory, caches, dispatchers. `assembleDebug` after each.

**Layer 5 — tests (the gate for this sub-milestone)**
9. `ZipComicSource` / `FolderComicSource` tests against the corpus (mixed image types **incl. AVIF and
   WebP**, nested folders, broken archive, giant page, odd ordering, missing entries, EXIF-rotated
   page). Assert that broken/missing entries and over-budget giant pages surface as
   `PageResult.Failed` (the comic stays open and pageable), **not** as a thrown exception that aborts
   the whole source. `PageExtractionCache` LRU/eviction +
   `MemoryBudget` tests. `test`. **1a-i milestone:** the engine resolves any corpus file to correctly
   ordered, EXIF-correct, memory-bounded page sources — proven green without a UI.

### Sub-milestone 1a-ii — Minimal paged reader UI (prove fidelity)

**Layer 3 — ViewModel**
10. `ui/reader/ReaderViewModel.kt` + `ReaderUiState` + `ReaderEvent`: open source via the factory,
    expose page count, current page, single-page paged mode, fit-screen default. `assembleDebug`.

**Layer 4 — UI**
11. `ui/reader/ReaderScreen.kt` + `ReaderScreenContent.kt`: immersive full-bleed pager, telephoto
    `ZoomableImage` per page, tap-to-toggle chrome, pinch / double-tap zoom, page slider. A
    `PageResult.Failed` page renders an error tile (retry affordance) instead of an image — paging
    past it must keep working.
12. Temporary open entry point: `ACTION_OPEN_DOCUMENT` (file) / `ACTION_OPEN_DOCUMENT_TREE` (folder)
    launcher in a composable (Context-bound, per the anti-pattern rule — **not** in the ViewModel;
    result passed up via event) to hand the reader a comic URI. **Call
    `takePersistableUriPermission` at pick time** — `ACTION_OPEN_DOCUMENT` grants only session-scoped
    access, so without this the resume-on-reopen flow (task 22) fails on the next app launch. Wire one
    nav route. `assembleDebug`.

**Layer 5 — tests**
13. `ReaderViewModel` state tests (Turbine: open → Loaded, page changes, error). `test`.
    **1a-ii milestone:** open a CBZ/folder, page through it, pinch-zoom sharply. (Fast-paging
    smoothness is gated on prefetch, which lands in 1c — the "zero jank" bar is claimed at 1c, task 21.)

### Sub-milestone 1b — PDF + all reading modes + LTR/RTL

14. **Layer 1 — dep:** add a maintained PdfiumAndroid fork to `libs.versions.toml`. *Verify exact
    version + AGP 9 / min SDK 34 compatibility and that it renders page→bitmap* (candidates:
    `io.github.oothp:android-pdf-viewer` or `com.github.mhiew:pdfium-android`). `assembleDebug`.
15. `reader/source/PdfComicSource.kt`: Pdfium render → capped bitmap → cache file (note the custom
    tile-source upgrade option). Integrate `PdfiumCore` lifecycle/`close()`.
16. Spread mode: combine two adjacent `PageImage` sources into **one** subsampling canvas (single
    zoom/pan gesture across the spread — not two independent images); cover-alone toggle, odd-count
    handling. Test the combined-source layout.
17. `ContinuousHorizontal` (paged-continuous) + `WebtoonVertical` (`LazyColumn` of subsampled images,
    scroll-tuned prefetch).
18. `ReadingDirection` Ltr/Rtl: reverse order + swipe; per-comic manual setting; webtoon aspect-ratio
    heuristic for default mode.
19. Tests: `PdfComicSource` against the corpus; mode-switch + direction ViewModel tests. `test`.
    **1b milestone:** read a PDF; switch single/spread/webtoon/horizontal; flip LTR↔RTL.

### Sub-milestone 1c — Fit/zoom polish, prefetch, resume, per-comic settings

20. Fit modes: width / height / screen / smart-fit. **Smart-fit** picks width- vs height-fit per page
    by aspect ratio (tall pages → fit-width so text is readable; wide/spread pages → fit-height),
    never cropping. Double-tap cycles fit↔zoom.
21. `reader/decode/Prefetcher.kt`: ±2 prefetch in reading order via `ComicSource.prefetch(index)`
    (warms the disk cache, no `PageImage` allocated); wire memory caps end-to-end; verify EXIF
    orientation on rotated pages.
22. Resume + per-comic settings: temporary DataStore store keyed by persisted comic URI (mode,
    direction, fit, last page). Restore on open, save on change. **Migrated to Room in Phase 2.**
23. Tests: fit-mode logic, resume round-trip, prefetch behavior. `test`.
    **Phase 1 milestone:** *open a CBZ/PDF/folder on a tablet and read it with sharp zoom, spreads,
    and zero jank — fidelity beats Mihon.*

## Dependencies

New, **versions to be verified at implementation time** per `docs/dependencies.md` (added in the
sub-milestone that first needs them, not all up front):

| Library | Group:artifact (candidate) | Added in | For | Notes |
|---|---|---|---|---|
| Apache Commons Compress | `org.apache.commons:commons-compress` | 1a-i | CBZ random-access over PFD | Pulled forward from Phase 5; one-entry extraction without whole-archive load |
| PdfiumAndroid (maintained fork) | `io.github.oothp:android-pdf-viewer` **or** `com.github.mhiew:pdfium-android` | 1b | PDF render | `barteksc` original is stale; pick a maintained fork, verify it renders page→bitmap and is AGP-9 clean |

Already in the catalog and central to this phase: `telephoto-zoomable-image-coil3`,
`telephoto-sub-sampling-image`, `coil-compose`, `androidx-datastore-preferences`.

## Open questions

1. **Resume / per-comic settings persistence in Phase 1.** Recommendation: a temporary **DataStore**
   store keyed by the persisted comic URI, migrated into the Room `ReadProgress` table in Phase 2.
   This avoids freezing the library Room schema before the `Series`/`Comic` model exists (a decision
   the process doc flags as significant). Acceptable, or introduce the `ReadProgress` Room table now?
2. **PDF fidelity path.** Start with capped-bitmap-to-cache (simpler) and upgrade to a custom
   tile-rendering `SubSamplingImageSource` only if needed — or build the custom tile source from the
   start for guaranteed sharpness on large BD scans?
3. **CBZ library choice.** Commons Compress over a PFD `SeekableByteChannel` is the recommended
   random-access path. Confirm pulling this Phase 5 dependency forward is acceptable (vs. a
   `ZipInputStream` index-and-skip workaround, which is slower per page).
4. **Minimal `ComicInfo.xml` Manga-field read in Phase 1?** Recommendation: **pull the one-field read
   forward.** The archive is already open, it's a few lines, and it gives real LTR/RTL auto-detect
   instead of relying on a manual setting + a fragile webtoon aspect-ratio heuristic. Full ComicInfo
   parsing still defers to Phase 2. Acceptable, or keep Phase 1 to the manual setting only?

5. **AVIF tiling + JXL decoder** (see task 1b). Two separate decisions:
   - **AVIF** — pending the `BitmapRegionDecoder` region-decode test, do we bundle a Coil/region AVIF
     decoder, or rely on native decode and accept whole-page fallback for AVIF? (min SDK 34 means AVIF
     full decode is always native; only tiling is in doubt.)
   - **JXL** — is JPEG XL in the Phase 1 corpus/scope at all? It has no native decoder, so "in scope"
     means bundling a Coil JXL decoder now; "out of scope" means deferring it and saying so. The Phase 1
     corpus currently lists only AVIF + WebP. Recommendation: **defer JXL** (mark out of Phase 1 scope)
     unless a real JXL comic is in the corpus. Resolves the `dependencies.md` ↔ product-plan §3 conflict.

## Verification

- `assembleDebug` succeeds after **every** task (incremental builds; never batch).
- `ktlintFormat` / `ktlintCheck` clean; files < 300 lines; testable `Screen` + `ScreenContent` pattern.
- `test` passes: each `ComicSource` against the weird-file corpus; `ReaderViewModel` state transitions
  (Turbine).
- **Manual (the real bar), on the Tab S11 / tablet emulator:**
  - Open a CBZ, a folder of images, and a PDF via the temporary picker.
  - Pinch- and double-tap-zoom a high-res page **(incl. an AVIF page)**: **sharp at full zoom, no
    aliasing, no nearest-neighbor** — confirm AVIF tiles rather than whole-page-decodes.
  - Page through quickly: no stutter (prefetch working), no OOM on a 4K double-page spread.
  - Switch single / spread / webtoon / horizontal; flip LTR↔RTL; verify spread cover-alone + odd-count.
  - Rotate a comic with EXIF orientation: renders upright.
  - Close and reopen: resumes the last page with the same per-comic settings.
  - Side-by-side with Mihon on the same file: ours is sharper and at least as smooth.
