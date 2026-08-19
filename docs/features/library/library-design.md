---
type: design
feature: library
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/library
---

# Library — Design

## Overview

Phase 2 ships a full library with background scanning, series grouping, cover thumbnails, rich
`ComicInfo.xml` metadata, and a two-screen library UI (cover grid → series detail → reader). The
prior Phase-1 home screen and file picker are removed; the library is now the app's start
destination.

## What was built

### Build config
- `gradle/libs.versions.toml`: added `androidxHilt = "1.2.0"` version, `androidx-hilt-work`,
  `androidx-hilt-compiler`, `androidx-work-runtime-ktx` (replaces `work-runtime`), and `kxml2`
  (for JVM unit testing of the XML parser).
- `app/build.gradle.kts`: wired `hilt-work` + `hilt-compiler` via KSP; added Room schema export
  KSP arg (`room.schemaLocation`).

### Data layer (sub-milestone 2a)
- `data/local/LibraryEntity.kt` — one row per watched folder root.
- `data/local/SeriesEntity.kt` — unique on `(library_id, name_key)` for case-insensitive grouping.
- `data/local/ComicEntity.kt` — one row per comic file; `comicHash` unique index links to progress.
- `data/local/ReadProgressEntity.kt` — keyed by `comicHash` (not a `Comic.id` FK); written by the
  reader whether or not a scan has run.
- `data/local/LibraryDao.kt`, `SeriesDao.kt`, `ComicDao.kt`, `ReadProgressDao.kt` — CRUD + joined
  queries; `SeriesDao` exposes `getSeriesWithStatsForLibrary` (single SQL join for cover + counts).
- `data/local/YattaDatabase.kt` — Room v1, `exportSchema = true`.
- `di/DatabaseModule.kt` — provides `YattaDatabase`, all DAOs, `WorkManager`, `@ThumbnailsDir File`.
- `data/ComicSettingsStore.kt` — `ComicSettings` gains `completed: Boolean`; `RoomComicSettingsStore`
  is the new binding with lazy DataStore fall-through migration; `DataStoreComicSettingsStore` kept
  as the fallback.
- `di/ReaderModule.kt` — now binds `RoomComicSettingsStore` as `ComicSettingsStore`.
- `YattaApplication.kt` — implements `Configuration.Provider` and wires `HiltWorkerFactory`.
- `ui/reader/ReaderViewModel.kt` — `persistSettings()` and `onCleared()` now stamp `completed =
  currentPage >= pageCount - 1`.

### Metadata & cover extraction (sub-milestone 2b)
- `model/ComicMetadata.kt` — rich fields added: `series`, `issueNumber`, `volume`, `summary`,
  `writer`, `penciller` (all nullable, additive).
- `data/scan/ComicInfoParser.kt` — pure XmlPull parser (object); called inside `ZipComicSource`
  and `FolderComicSource` `metadata()` implementations; never called from the scan worker directly.
- `data/scan/FilenameParser.kt` — regex heuristic: strips year, issue/volume/number suffixes to
  extract series name + optional issue number. Pure Kotlin, `@Singleton` for injection.
- `data/scan/CoverThumbnailExtractor.kt` — two-pass `BitmapFactory` decode to a ≤256px JPEG;
  uses `PageExtractionCache.fileFor(comicId, 0)` as the decode seam after `source.openPage(0)`.
- `reader/source/ZipComicSource.kt` — `allEntries` enumerated once in constructor; `comicInfoEntry`
  cached lazily; `metadata()` returns rich fields from `ComicInfoParser`.
- `reader/source/FolderComicSource.kt` — `metadata()` checks `provider.listNames()` for a
  case-insensitive `comicinfo.xml` and delegates to `ComicInfoParser`.

### Repositories, worker, DI (sub-milestone 2c)
- `model/ScanState.kt`, `Library.kt`, `Series.kt`, `Comic.kt`, `ReadProgress.kt` — domain models.
- `data/LibraryRepository.kt` — CRUD + mapping from entities to domain models; `getSeriesById`
  uses a single-series stats join; `getSeriesForLibrary` uses the full stats flow.
- `data/ScanRepository.kt` — enqueues `LibraryScanWorker` with `KEEP` policy; maps `WorkInfo` to
  `ScanState` flow.
- `data/scan/LibraryScanWorker.kt` — `@HiltWorker` / `CoroutineWorker`. Four-phase algorithm:
  1. Recursive `ContentResolver` tree walk (single cursor per directory level, mixed-leaf classifier).
  2. Open each source, collect metadata, close.
  3. Group by series name → upsert series entities → upsert comics with correct `seriesId`.
  4. Extract covers with a 4-wide semaphore on `Dispatchers.IO`.

### Library UI (sub-milestone 2d)
- `ui/library/LibraryViewModel.kt` + `LibraryUiState` — `flatMapLatest` over `getLibraries()`,
  combined with series flow and scan state. `WhileSubscribed(5000)` sharing.
- `ui/library/SeriesDetailViewModel.kt` + `SeriesDetailUiState` — driven by `seriesId` nav arg
  via `SavedStateHandle`.
- `ui/library/LibraryScreen.kt` — SAF tree-picker launcher; delegates to `LibraryScreenContent`.
- `ui/library/LibraryScreenContent.kt` — `LazyVerticalGrid` (2–4 col adaptive), scan progress
  banner, `DockedSearchBar`, empty state, FAB for "Add folder".
- `ui/library/SeriesDetailScreen.kt` + `SeriesDetailScreenContent.kt` — cover image header,
  issue `LazyColumn` with progress bars, "Continue/Start Reading" button.
- `ui/navigation/YattaNavHost.kt` — start destination changed to `library`; series detail route
  `library/series/{seriesId}` with `Long` nav arg; reader route unchanged.
- `ui/home/HomeScreen.kt`, `ui/reader/ComicPicker.kt` — **deleted** (library owns the folder-picker
  flow).

### Tests (Layer 5)
- `data/scan/ComicInfoParserTest.kt` — 9 JUnit 5 tests (happy path, partial, malformed, RTL/LTR).
- `data/scan/FilenameParserTest.kt` — 8 JUnit 5 tests covering common patterns, years, dash notation.
- `androidTest/data/local/DaoTest.kt` — 9 instrumented tests (CRUD, upsert, FK cascade).
- `ui/library/LibraryViewModelTest.kt` — 5 JUnit 5 / Turbine tests (Empty, Loaded, scan state,
  AddLibraryRoot, SearchQueryChanged).

## Design decisions

- **`ReadProgress` keyed by `comicHash`** — the reader writes progress with only a URI hash,
  before any scan has run. A `Comic.id` FK would require sentinel rows; the hash sidesteps this
  entirely.
- **DataStore → Room migration is lazy** — `RoomComicSettingsStore.load()` falls through to
  `DataStoreComicSettingsStore` on the first open, writes to Room, and never reads DataStore again.
  No migration job at startup.
- **ComicInfo.xml parsing lives in the sources** — `ZipComicSource.metadata()` and
  `FolderComicSource.metadata()` call `ComicInfoParser` directly. The scan worker just calls
  `source.metadata()` and never touches the XML parser. This keeps format logic behind `ComicSource`
  as the architecture doc mandates.
- **Two-phase scan worker** — metadata collection (Phase 2) and DB writes (Phase 3) are separated
  so comics are always inserted with their correct `seriesId` (no placeholder FK and no separate
  reparent step). Covers (Phase 4) run in parallel with a semaphore-bounded 4-wide pool.
- **Series cover = lowest-issue-number comic** — deterministic, computed during the Phase 3
  sort before insertion; `setCoverComicId` is called on the first comic in sorted order.
- **Single library root for Phase 2** — `LibraryViewModel` observes `getLibraries().firstOrNull()`;
  multi-root is a Phase 5 item.

## Known gaps

- `PdfComicSource` still does not parse `ComicInfo.xml` — *no issue: correct behaviour, PDFs don't
  embed it.* Metadata **write-back** for PDF is a different question, tracked in #88.
- **Tablet split-pane — decided against, not deferred (2026-08-13).** Closed. Phase 4 built the
  `NavigableListDetailPaneScaffold` (Pillar B) and **rejected it on device evidence**: it crushed the
  editorial library into a narrow column beside an empty pane. Series detail stays a pushed route at
  every window size — see [[window-adaptivity-design]]. No `ListDetailPaneScaffold` survives in the
  tree.
- **Reading-status badge query cost** — *no issue: unmeasured, but not observed.* The join is
  pre-computed in `SeriesDao.getSeriesWithStatsForLibrary`; the 2026-08-10 device pass ran a real
  633-comic / 20-series library with no perceptible delay. Index tuning ahead of an actual symptom
  would be speculative.
- **The deprecated-overload note is stale — closed, both halves are gone.** `DockedSearchBar` has no call
  sites at all (polish-14 replaced library search with the glass field), and `WindowWidthSizeClass`
  now comes from `androidx.window.core.layout`, which is not deprecated.
- **The 3 `PdfComicSourceTest` failures are fixed.** The JVM suite has been green since long before
  the 2026-08-19 audit, which measured 835 unit tests passing.
