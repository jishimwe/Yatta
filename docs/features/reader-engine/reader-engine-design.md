---
type: design
feature: reader-engine
status: implemented
tags:
  - type/design
  - status/implemented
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

Checked against the tree on 2026-08-20. The heading has always claimed all four were resolved later;
two were not — both are now fixed (2026-09-23, #79):

- `intrinsicSize` is `null` for AVIF (no pure-JVM header parser yet), so AVIF giant-page detection is
  skipped and telephoto tiles it anyway — *no issue: accepted.* `ImageHeaderReader` documents the
  `null`-means-"let telephoto tile it" contract, and AVIF is a rare page format in comic archives.
- **Folder cache keys ignoring mid-session content changes — fixed.** `FolderPageProvider.signature`
  exposes a cheap size+mtime signature per entry; `PageExtractionCache.getOrPut` records it in a
  sidecar file and re-extracts on mismatch instead of serving stale bytes. Archive sources leave the
  signature `null` (their bytes come from a channel held open for the source's lifetime, so they
  can't drift mid-session the way a folder's files can).
- **Folder enumeration being top-level only — fixed.** `ContentResolverFolderProvider` (and the
  androidTest's file-backed provider) now recurse the whole tree, so a folder comic whose pages sit
  in per-chapter subfolders (`ch01/001.jpg`, `ch02/001.jpg`, …) is read completely; hidden/system
  entries (dotfiles, `__MACOSX`) are skipped at any depth. `LibraryScanWorker.walkTree` needed no
  change — it already recurses into directories with no top-level images to find the directory that
  has them, so it doesn't turn every folder-of-folders into one comic.
- The `KT-73255` annotation-target friction was resolved by pinning Hilt qualifiers with `@param:`.

## Sub-milestone 1a-ii — Minimal paged reader UI (complete)

### Overview

The first surface that actually *renders* a comic: a Hilt `ReaderViewModel` that opens a source
through `ComicSourceFactory` and hoists `ReaderUiState`, an immersive full-bleed `HorizontalPager`
of telephoto-tiled pages with pinch / double-tap zoom and tap-to-toggle chrome, and a temporary SAF
open entry point wired through a two-route nav graph. `assembleDebug`, `ktlintCheck`, and `test` are
green.

### What was built

**State & ViewModel** (`ui/reader/`)
- `ReaderUiState.kt`: sealed `Loading | Loaded | Error`. `Loaded` carries `pageCount`, `currentPage`,
  and the eventual `readingMode` / `direction` / `fitMode` / `chromeVisible` fields (1a-ii uses
  Single / Ltr / Screen). `Error` holds a `@StringRes` id, not a raw string. Plus `ReaderEvent`
  (`Open` / `PageChanged` / `ToggleChrome`).
- `ReaderViewModel.kt` (`@HiltViewModel`): opens via `ComicSourceFactory` off-thread, owns the open
  `ComicSource`, serves pages on demand through `suspend fun loadPage(index)` (the UI calls it per
  visible page; the disk cache makes repeats cheap). `close()` runs on a detached `NonCancellable`
  scope in `onCleared` (viewModelScope is already cancelled there). Open failures map to a string id
  (`UnsupportedComicFormatException` → unsupported; everything else → generic).

**UI** (`ui/reader/`)
- `ReaderScreen.kt`: stateful host — `hiltViewModel()`, `collectAsStateWithLifecycle`, fires `Open`
  once per `input`.
- `ReaderScreenContent.kt`: stateless/testable. Black full-bleed `Box`; spinner for `Loading`,
  message for `Error`, and `LoadedReader` (the pager + chrome) for `Loaded`. Pager settle reports
  `PageChanged` via `snapshotFlow { settledPage }`; the page `Slider` (shown only when `pageCount > 1`)
  seeks the pager. Chrome (top bar + slider) is `AnimatedVisibility`-gated on `chromeVisible`.
- `ReaderPage.kt`: one page. `produceState` keyed by `(index, retryKey)` calls `loadPage`; spinner
  while null, `SubSamplingImage` + `rememberSubSamplingImageState` + `Modifier.zoomable` for
  `Image`, and a retry tile for `Failed` (retry just bumps `retryKey`). Paging past a failed page
  keeps working because each page loads independently.
- `ComicPicker.kt`: the temporary open entry point. `Context`-bound SAF launchers
  (`OpenDocument` for a file, `OpenDocumentTree` for a folder) — **not** in the ViewModel. Each pick
  calls `takePersistableUriPermission` immediately, then hands a `ComicInput` up via `onPicked`.

**Home & navigation**
- `ui/home/HomeScreen.kt`: Phase-1 launcher — just the `ComicPicker`; routes a pick up.
- `ui/navigation/YattaNavHost.kt`: two routes, `home` → `reader?uri=…&isFolder=…`. The picked,
  permission-held URI is serialised into the reader route and rebuilt into a `ComicInput`.
- `MainActivity.kt` now hosts `YattaNavHost()` instead of the Phase-0 empty home.

**Tests** (`ReaderViewModelTest.kt`, Turbine + MockK, all green): open → `Loaded` (page count),
page change, chrome toggle, generic open failure, unsupported-format failure, `loadPage` delegation,
and `loadPage` → `Failed` when no source is open. `ComicSourceFactory` / `ComicSource` are mocked;
telephoto's `SubSamplingImageSource` mocks fine with `mockk(relaxed = true)`.

### Design decisions

- **Picker on a home route, not an `Idle` reader state.** Keeping `ReaderUiState` exactly
  `Loading | Loaded | Error` (as the plan specifies) meant the reader always has an `input`. The
  temporary picker therefore lives on a `home` route that navigates into the reader with the
  persisted URI — no extra idle state, and the entry point is trivially deleted when the Phase-2
  library replaces it.
- **`loadPage` is a suspend accessor, not state.** Per-page pixels don't belong in `ReaderUiState`
  (it would force the VM to hold N decoded sources). The UI pulls each visible page via
  `produceState`; retry is a local `retryKey` bump, so a `Failed` page recovers without touching VM
  state or disturbing its neighbours.
- **`@StringRes` id in `Error`, not a String.** Honours "no hardcoded strings" and keeps `Context`
  out of the ViewModel; the content composable resolves it with `stringResource`.
- **Zoom/tap come from telephoto.** `Modifier.zoomable(state, onClick = …)` already does pinch,
  fling, and double-tap-to-zoom (cycle); `onClick` toggles chrome. No custom gesture code — fidelity
  path stays telephoto's.
- **Format detection by magic bytes, not extension** (`reader/ArchiveFormat.kt`,
  `archiveFormatFromMagic`). A `.cbz` is frequently a mislabelled RAR (found during 1a-ii testing: a
  "Dragon Ball" `.cbz` was actually `Rar!…`). The factory sniffs the leading bytes first — a real
  ZIP opens regardless of extension, and RAR/7z throw `UnsupportedComicFormatException` (→ the
  "not supported yet" tile) instead of dying inside the ZIP parser with a generic "couldn't open".
  Falls back to extension/MIME when the header is unreadable. Pure detection is unit-tested; the
  open-failure path now logs the underlying exception.

### Known gaps (resolved in later sub-milestones / phases)

Checked against the tree on 2026-08-20. Four of five resolved as the heading claims; the EXIF one
did not.

- **EXIF orientation across the reader pipeline — fixed (#78).** Bytecode inspection of telephoto
  0.19.0 (`FileImageSource` → `PooledAndroidImageRegionDecoder` → `ExifMetadata.read` →
  `AndroidImageRegionDecoder` + `ExifAwareBitmapPainter`) confirmed it already auto-orients tiled
  decode for all 8 EXIF orientations via `ExifInterface`, so display surfaces must not re-apply
  `PageImage.orientation`. The real gaps were elsewhere and are now fixed: `SpreadCompositor`
  decodes upright via `decodeScaledLongestEdge` (`ImageDecoder` + EXIF-aware `BitmapFactory`
  fallback) instead of raw `BitmapFactory.decodeFile`; `ImageHeaderReader.read(file)` reads up to
  64 KB so APP1 segments no longer hide SOF markers; `PageResolution` and all five file/archive
  `ComicSource.pageDimensions` implementations return EXIF-oriented dimensions via
  `ImageHeaderReader.readOriented`; `BitmapDownscaler`'s legacy `BitmapFactory` fallback applies
  EXIF orientation; and the misleading KDocs on `PageImage`, `ExifOrientation`, and
  `ExifOrientationReader` are corrected.
- **Prefetch** was resolved in 1c — `Prefetcher.kt`, with every `ComicSource` implementing
  `prefetch`.
- **Single / Ltr / Screen only** was resolved in 1b: spread, webtoon and horizontal-continuous all
  ship, and reading direction has its own resolution chain ([[reader-direction-resolution-design]]).
- **Resume / per-comic settings** was resolved in 1c (task 22); progress is now Room-backed, with a
  reading-mode and direction pin per comic.
- **`metadata()` seeding reading direction** was resolved in 1b, wired with the LTR/RTL work.

## Sub-milestone 1b — PDF + all reading modes + LTR/RTL (complete)

### Overview

PDF source via Android's built-in `PdfRenderer`, all four reading modes (Single, Spread, WebtoonVertical,
ContinuousHorizontal), LTR/RTL reversal, and the webtoon aspect-ratio heuristic. `assembleDebug`,
`ktlintCheck`, and `test` are green.

### What was built

**PDF source** (`reader/source/`)
- `PdfDocumentRenderer.kt`: interface (`pageCount`, `pageDimensions`, `render`, `close`) that decouples
  `PdfComicSource` from Android's `PdfRenderer`, enabling pure-JVM unit tests with MockK.
- `PdfComicSource.kt`: renders pages at 3× PDF user-space scale (~216 DPI), capped by
  `MemoryBudget.maxPageDimensionPx`, written to the disk page-cache as lossless PNG. Uses a `Mutex`
  to serialise `PdfRenderer.Page` access (Android only allows one open page at a time). `intrinsicSize`
  is `null` (dimensions are baked at render time, and the webtoon heuristic skips PDF pages intentionally).
- `AndroidPdfDocumentRenderer` (internal, in `PdfComicSource.kt`): production `PdfDocumentRenderer`
  wrapping Android's `PdfRenderer`; closes both renderer and PFD in `close()`.

**Why built-in `PdfRenderer` instead of a pdfium fork:** at min SDK 34 the built-in renderer is
solid, and adding a JitPack pdfium fork introduces AGP-9 compatibility risk without a quality gain for
the capped-bitmap approach used in 1b. Upgrade path: swap `AndroidPdfDocumentRenderer` for a
pdfium-backed impl in Phase 1c if profiling shows softness on large BD scans.

**Spread compositor** (`reader/decode/`)
- `SpreadCompositor.kt` (`@Singleton`): pre-stitches two adjacent page cache files into a single
  landscape PNG, stored under a spread-specific raw key (`${comicId}_sp_${left}_${right}`) via the
  new `PageExtractionCache.getOrPutRaw`. Each page is decoded at `maxPageDimensionPx / 2` (half the
  per-page budget per side) so the combined bitmap stays within budget. Black background; recycled
  immediately after PNG write. Subsequent visits are instant (cache hit).
- `PageExtractionCache.getOrPutRaw(rawKey, extract)`: added alongside `getOrPut` — same atomic
  temp→rename + per-key de-dup semantics but keyed by an arbitrary string (for spread entries).

**Phase 1c upgrade path for spread:** the stitch-to-cache approach correctly achieves "one gesture
drives the whole spread" (single telephoto source) without a custom `SubSamplingImageSource`. The
upgrade to a custom tile source that dispatches tile requests to individual page files (no full-page
decode) is noted for Phase 1c if memory profiling shows pressure on large BD scans.

**ViewModel** (`ui/reader/`)
- `ReaderViewModel`: added `cache: PageExtractionCache` and `spreadCompositor: SpreadCompositor`
  dependencies. `loadSpread(leftIndex, rightIndex)` pre-populates both cache entries via `openPage`,
  then delegates to `SpreadCompositor.stitch`; -1 indices fall back to `loadPage` (cover-alone /
  odd-count last page).
- `currentComicId: String?` stored at open time via `comicIdFor(input.uri)` — the same hash used by
  the engine's cache, so resume and spread-cache keys are always consistent.
- Webtoon heuristic: `inferAndApplyReadingMode` peeks at the first 3 pages' `intrinsicSize` after
  open (asynchronously). If >50% are taller than 2.5× their width, mode switches to
  `WebtoonVertical`. PDF pages (null `intrinsicSize`) are skipped; PDF comics always start in Single.
- New events: `SetReadingMode(mode)` and `SetDirection(direction)` update `Loaded.readingMode` /
  `Loaded.direction` respectively.

**UI** (`ui/reader/`)
- `ReaderUiState`: added `SetReadingMode` and `SetDirection` sealed event variants.
- `ReaderPage.kt`: added `SpreadPage(leftIndex, rightIndex, loadSpread, …)` for spread pager items,
  and `WebtoonPage(index, loadPage, defaultHeight, …)` that sizes to `intrinsicSize` aspect ratio
  once loaded (falls back to `defaultHeight` while loading or when size is unknown).
- `ReaderScreenContent.kt`: `LoadedReader` dispatches to `SinglePager`, `SpreadPager`,
  `WebtoonReader`, or `ContinuousHorizontalReader` based on `readingMode`. RTL is handled uniformly
  via `reverseLayout = rtl` on `HorizontalPager` / `LazyRow`; within each spread item, left/right
  indices are swapped for RTL by `spreadIndices()`. `ReaderChrome` is shared across all modes; the
  page slider is hidden in webtoon mode (continuous scroll has no meaningful "current page" concept).
  `ReaderScreenContent` now takes `loadSpread` as an additional parameter.
- `ReaderScreen`: passes `viewModel::loadSpread` to content.

**Factory & DI**
- `ComicSourceFactory`: PDF path now opens a PFD and creates `PdfComicSource` via
  `AndroidPdfDocumentRenderer`; takes `MemoryBudget` injection.
- `ReaderModule`: `MemoryBudget` is now a `@Singleton` binding (shared between cache and factory);
  `providePageExtractionCache` consumes it. `SpreadCompositor` is provided automatically via Hilt
  `@Inject` + `@Singleton`.

**Tests** (all green)
- `PdfComicSourceTest`: mocks `PdfDocumentRenderer` (interface, no Android) and static
  `Bitmap.createBitmap` via `mockkStatic`. Tests: `pageCount` delegation, `openPage` returns
  `Image` and caches the file, out-of-range returns `MissingEntry`, `metadata`, `prefetch`.
- `ReaderViewModelTest`: new tests for `SetReadingMode`, `SetDirection`, events ignored when not
  `Loaded`, `loadSpread` returns `Failed` with no open source, and `loadSpread` fallbacks for
  single-index spreads (-1 left / -1 right).

### Design decisions

- **PdfRenderer over pdfium fork** — see note above.
- **Stitch-to-cache for spread** — pre-rendering to a single PNG avoids custom `SubSamplingImageSource`
  implementation complexity while correctly achieving a single zoom canvas. Phase 1c upgrade noted.
- **`intrinsicSize = null` for PDF pages** — dimensions are baked into the rendered bitmap; the
  webtoon heuristic correctly skips PDFs (null → `checkedCount` stays 0 → no mode change).
- **Webtoon heuristic is async and non-blocking** — the initial `Loaded` state emits with `Single`
  mode; the mode switch to `WebtoonVertical` follows asynchronously after peeking 3 page headers.
  For ZIP/folder sources, header reads are cheap (no full decode).
- **`@param:IoDispatcher` pattern** — consistent with existing `@param:ApplicationContext` and
  `@param:IoDispatcher` patterns in the codebase (avoids KT-73255 annotation-target friction).
- **`PageExtractionCache.getOrPutRaw`** — raw-key variant for composite cache entries; same LRU
  eviction semantics as the indexed variant.

### Known gaps (resolved in 1c)

All gaps listed here were resolved in sub-milestone 1c. Nothing outstanding, so nothing to track.

## Sub-milestone 1c — Fit/zoom polish, prefetch, resume (complete)

### What was built

**Fit modes** (`model/FitMode.kt`, `ui/reader/ReaderPage.kt`)
- `FitMode.resolveForSize(intrinsicSize)`: pure extension function that maps `Smart` → `Width` (tall
  pages) or `Height` (wide/square pages), with a `Screen` fallback when size is unknown. Testable
  without a Compose runtime.
- `FitMode.toContentScale(intrinsicSize)`: UI-layer extension in `ReaderPage.kt` that maps the
  resolved `FitMode` to a telephoto `ContentScale` (`FillWidth` / `FillHeight` / `Fit`). Applied to
  `ZoomableState.contentScale` in `PageImageSurface`, so telephoto's double-tap zoom uses the correct
  initial fit as its "zoom-out" target.
- `ReaderEvent.SetFitMode` added; handled in `ReaderViewModel`. `FitMode.Screen` is the default for
  first opens.
- Fit mode selector added to the top-bar overflow menu (below a divider from the reading mode list).
  String resources: `reader_fit_width/height/screen/smart`, `reader_menu_fit`, `reader_menu_more`.

**Prefetcher** (`reader/decode/Prefetcher.kt`)
- `Prefetcher(scope, ioDispatcher, radius = 2)`: on `warmAround(source, page, pageCount)`, launches
  `source.prefetch(idx)` for each index in `[page-2, page+2]` (clamped, excluding `page` itself).
  Jobs outside the new window are cancelled; active jobs in the window are not restarted. Uses
  `runCatching` so a prefetch failure never surfaces to the caller.
- Created with `viewModelScope` in `ReaderViewModel` constructor (no Hilt injection needed);
  `cancel()` called in `closeSource()`.
- Triggered from `onPageChanged`: `prefetcher.warmAround(src, index, pageCount)`.

**Resume + per-comic settings** (`data/ComicSettingsStore.kt`, `di/ReaderModule.kt`)
- `ComicSettingsStore` interface + `DataStoreComicSettingsStore` implementation (Preferences DataStore,
  file name `comic_settings`, keys namespaced by `comicId`). Stores page, mode, direction, fit.
- `ComicSettings` data class with all four fields.
- Hilt: `ReaderModule` converted to `abstract class` with `@Binds` for the interface + a `companion
  object` for `@Provides` methods (standard Hilt pattern for mixed abstract/object modules).
- On `open()`: `settingsStore.load(comicId)` → restore all four fields; `inferAndApplyReadingMode`
  is skipped when saved settings exist.
- On `onPageChanged`, `setReadingMode`, `setDirection`, `setFitMode`: `persistSettings()` launches a
  coroutine to `settingsStore.save(comicId, ...)` with the current state snapshot.

**Tests** (all green)
- `FitModeTest`: 7 cases covering `resolveForSize` for all modes + Smart with null/tall/wide/square.
- `PrefetcherTest`: 5 cases — prefetch within radius, current page excluded, clamped at start/end,
  cancel clears jobs.
- `ReaderViewModelTest`: 6 new tests — `SetFitMode` updates state, ignored when not Loaded; open
  restores saved settings; settings saved on page/mode/fit/direction change.

### Design decisions

- **`ZoomableState.contentScale` set per recomposition** — telephoto's `contentScale` is a `var`
  property on `ZoomableState`; setting it in the composable body is the idiomatic approach and
  correctly updates the double-tap zoom target when the mode changes.
- **`resolveForSize` in model layer, `toContentScale` in UI layer** — keeps `FitMode.kt` testable
  without Compose runtime. Smart fit resolves to `Width` for tall pages (height > width) and `Height`
  for wide/square pages, matching the plan's "tall pages → fit width for readability, wide → fit height."
- **`ComicSettingsStore` as an interface** — enables MockK mocking in ViewModel tests without a
  DataStore instance; the concrete `DataStoreComicSettingsStore` is only bound in the Hilt module.
- **Prefetcher in ViewModel scope, not Hilt-injected** — the prefetcher's lifetime matches the ViewModel;
  it's created with `viewModelScope` in the constructor, so there's no need for a Hilt binding.
- **`persistSettings()` snapshots state before launching** — reads `_uiState.value` synchronously
  (on the main thread via `update`) before launching the DataStore coroutine, so the saved values
  always reflect the state at the point of the event.

### Post-1c fixes

- **Spread pager now honours resume (2026-06-25).** `SpreadPager`'s `rememberPagerState` was created
  without an `initialPage`, so it always opened at the cover — and because the app is tablet-first
  (`LoadedReader` auto-switches Single→Spread in landscape), resume was silently defeated on tablets
  *and* the saved page was overwritten with 0 by the first `settledPage` emission. Fixed by seeding
  `initialPage = layout.slotIndexForPage(state.currentPage)` (the slot that contains the saved content
  page); `slotIndexForPage` lives in `SpreadLayout.kt` and is covered by `SpreadLayoutTest`.

### Known gaps (deferred to later phases)

Checked against the tree on 2026-08-20 — two of the four have since been closed by other features.

- **Slider seeking the spread pager — fixed.** Closed. The spread pager's `PageSelector` maps the
  content index through `layout.slotIndexForPage` and scrolls to that slot, with the same-slot case
  reporting directly so the dock's committed hold clears (`SinglePager.kt`, #42). Landed with the
  reader-immersion calibration work.
- **Webtoon / continuous scroll-offset resume → #68.** Both modes emit `PageChanged`, so resume is
  page-granular now rather than absent — but a long strip still resumes at the top of the page you
  stopped on, not where you stopped.
- **Webtoon page zoom — fixed.** Closed. `WebtoonPage` renders through the shared `PageImageSurface`
  (`ReaderPage.kt:206`), which attaches telephoto's `.zoomable(...)`; webtoon pages are no longer
  non-zoomable.
- **EXIF orientation display — fixed (#78).** See Sub-milestone 1a-ii's gap note above: telephoto
  0.19.0 already auto-orients `FileImageSource` tiles; the actual bugs in `SpreadCompositor`,
  `ImageHeaderReader`, `PageResolution`, `ComicSource.pageDimensions`, and `BitmapDownscaler`'s
  legacy fallback are fixed.
