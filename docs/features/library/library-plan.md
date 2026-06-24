---
type: plan
feature: library
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/library
---

# Library — Plan

## Context

Phase 1 ships a working reader with no library: the user opens one comic at a time via an ad-hoc
SAF picker and is shown a plain home screen. Phase 2 replaces this with a real library:
the user points the app at a folder, it scans in the background, and the result is a
series-grouped cover grid they can browse and tap to read.

**Milestone (from the product plan):**
> Point at a folder of 500+ comics → fast scan → browse a real series-grouped library → tap to read.

## Scope

**Included:**

- `HiltWorkerFactory` wiring in `YattaApplication` (prerequisite for `@HiltWorker`)
- Room database (`YattaDatabase`) with entities: `LibraryEntity`, `SeriesEntity`, `ComicEntity`,
  `ReadProgressEntity`
- DAOs: `LibraryDao`, `SeriesDao`, `ComicDao`, `ReadProgressDao`
- `RoomComicSettingsStore` — the Room-backed implementation of the existing `ComicSettingsStore`
  interface, persisting per-comic page/mode/direction/fit/**completed** plus `lastReadAt`. It is the
  Phase-2 read-progress persistence (a full `ReadProgressRepository` with bookmarks etc. stays a
  later concern). `ComicSettingsStore` stays the interface the reader binds to, re-backed by Room
  with lazy fall-through to DataStore so existing progress isn't lost
- Rich `ComicMetadata` model (Series, Number, Volume, Summary, Writer, Penciller, ReadingDirection)
- `ComicInfoParser`: reads `ComicInfo.xml` from inside a CBZ or folder, maps it to rich `ComicMetadata`
- `FilenameParser`: regex-based heuristic for `Series Name vXX #NNN (YYYY)` → series name + issue number
- Cover thumbnail extraction: open each comic via the existing `ComicSourceFactory`, extract page 0,
  write a JPEG thumbnail (≤256 px wide) to internal storage, store the path in `ComicEntity`
- `LibraryScanWorker` (`CoroutineWorker` + `@HiltWorker`): given a persisted SAF tree URI, enumerate
  children via `ContentResolver` (not `DocumentFile`), detect archive/folder comics, parse metadata,
  extract covers, upsert to Room; reports progress via `setProgress` / `WorkInfo`
- `LibraryRepository`: `Series`/`Comic` CRUD, series grouping, sort (title / added / last read),
  filter by reading status (unread / in-progress / read), basic search (title/series)
- `ScanRepository`: start/cancel scan, expose scan state as `Flow<ScanState>`
- `LibraryScreen` + `LibraryScreenContent`: series cover grid (`LazyVerticalGrid`), scan-progress
  banner, FAB/action to pick a library root, reading-status chips, search bar
- `SeriesDetailScreen` + `SeriesDetailScreenContent`: cover, series name, issue list, "Continue
  reading" button; on a tablet (expanded width) displayed in the detail pane of
  `NavigableListDetailPaneScaffold`
- Updated `YattaNavHost` — library as the start destination; library → series detail → reader routes
- `HomeScreen` (and the `ui/home/` package) removed — replaced by `LibraryScreen`
- The SAF tree-picker + `takePersistableUriPermission` logic from `ComicPicker` is reused for the
  library's "Add folder" action (kept in a composable, never the ViewModel). The single-file
  `OpenDocument` picker is no longer an entry point; once the tree-picker logic is migrated into the
  library UI, `ComicPicker` itself is deleted

**Excluded (deferred):**

- Metadata write-back (`ComicInfo.xml` editor) — Phase 5
- Collections, tags, bookmarks, credits — Phase 5
- Cover-driven palette theming — Phase 3 (design pass)
- Shared-element cover → reader transition — Phase 3
- Multiple watched folders — Phase 5 (single root folder for now)
- Duplicate detection — Phase 5
- Incremental re-scan (file-watcher) — manual re-scan button is enough for Phase 2
- Custom series covers / colors — Phase 3
- Full-text search across credits — later

## Approach

### Why this approach

**SAF + ContentResolver, not DocumentFile.** The architecture doc already specifies this: on a
folder of 500+ comics, `DocumentFile.listFiles()` is O(n) IPC calls — it takes tens of seconds.
`ContentResolver.query(treeUri, ...)` with `DocumentsContract.Document.*` projection fetches all
children in a single cursor. This is the only viable approach for large libraries. Phase 1 already
proves the pattern in `ContentResolverFolderProvider`, but that enumerator is **top-level only**
(its own doc comment notes nested-folder recursion is "a later concern"). The scan worker needs a
**recursive** descent that re-queries `buildChildDocumentsUriUsingTree` for each child directory, so
we add a recursive enumerator in `data/scan/` (reusing the same single-cursor-per-level technique)
rather than reusing the top-level provider directly.

**Room for ReadProgress.** `DataStoreComicSettingsStore` was always a Phase-1 placeholder; its
own comment says "Migrated to the Room ReadProgress table in Phase 2." The Room table stores all
four per-comic settings (page, mode, direction, fit) plus `completed` and `lastReadAt`. Migration
is lazy: `RoomComicSettingsStore.load()` falls through to the DataStore if no Room row exists,
then writes the result to Room — so nothing is lost on the first open after the upgrade.

`completed` is made **authoritative** rather than derived: `ComicSettings` gains a `completed:
Boolean`, which `ReaderViewModel` computes from state it already holds (`currentPage >=
pageCount - 1`) when persisting; `save()` additionally stamps `lastReadAt = now()`. This keeps
per-page-turn saves free of any extra DB read. The library reading-status query then trusts
`completed` for "read", and treats a missing row or `page == 0` as "unread", everything else
"in-progress".

**`ReadProgress` is keyed by `comicHash`, not by the Room `Comic.id`.** `comicIdFor(uri)` (the
existing identity used by both the disk cache and the resume store) is a **32-char prefix of the
hex SHA-256** of the persisted URI — not the full hash, and not a Room row id. The reader can open
any file straight from the picker *before* a scan has inserted a `ComicEntity`, so a `Long` foreign
key to `ComicEntity` would force an orphan/sentinel row on every ad-hoc open. Keying
`ReadProgressEntity` by the `comicHash` string sidesteps that entirely: the hash exists at open time
regardless of scan state, and `ComicEntity.comicHash` links a scanned comic to its progress row.
This is a deliberate departure from the conceptual `ReadProgress(comicId: Long)` shape in the
product plan's ER diagram — see Resolved decisions.

**Cover thumbnail via ComicSourceFactory.** Page 0 extraction is already solved by the Phase-1
engine. Rather than a separate thumbnail decoder, we open each comic through `ComicSourceFactory`,
call `openPage(0)` (which extracts page 0 into `PageExtractionCache`), then locate the cached file
with `cache.fileFor(comicId, 0)` and downscale it with Android `BitmapFactory`. We do **not** try to
read a path out of the telephoto `SubSamplingImageSource` — it exposes no public file path; the
cache file is the seam. Sizing uses two passes: `inJustDecodeBounds` to read the page's real
dimensions, then `inSampleSize` chosen so the result lands just above the ~256-px target (a fixed
sample size can't hit a consistent width because comic pages range ~1000–2400 px wide), optionally
followed by an exact `createScaledBitmap`, compressed to JPEG quality 85. This reuses the existing
decode + disk-cache path.

**Series grouping.** Primary key: `ComicInfo.xml` `<Series>` field. Fallback: `FilenameParser`
extracts the series name by stripping the trailing issue/volume/year suffix from the base filename.
Comics with no extractable series name are placed in a synthetic "Standalone" series per library
root. Series identity within a library root is the trimmed, lowercase name, stored as a separate
`nameKey` column so the original-case `name` can still be shown; the unique index lives on
`(libraryId, nameKey)` so `Batman` and `batman` collapse to one series.

**Single library root for Phase 2.** Multiple watched folders and incremental file-watching are
explicit Phase 5 items in the product plan. A manual "Re-scan" button is sufficient for Phase 2.

**Mixed library: archive files _and_ loose image folders are both comic leaves.** The library is
mixed, so the recursive walk must classify each directory it descends into as either a *grouping
folder* (recurse) or a *comic folder* (a leaf of page images). Classification rule, applied per
directory after its single child-cursor query:
- If the directory directly contains ≥1 archive/PDF child → it is a **grouping folder**: each such
  file is a comic, and the walk recurses into any subdirectories.
- Else if it directly contains ≥1 image child (jpg/jpeg/png/webp/gif/avif) → it is a **comic
  folder**: the whole directory is one folder-comic (`ComicInput.Folder`), and we do **not** recurse
  into it.
- Else (only subdirectories) → recurse.

This handles `Comics/Batman/Batman 001.cbz` (archives in series subfolders) and
`Comics/Batman/Batman 001/page001.jpg` (image folders) side by side. The image-extension set lives
in one place reused by both this classifier and the existing `FolderComicSource` image filter.

### Sub-milestones

| # | Name | Scope |
|---|------|-------|
| 2a | Data layer | Room schema, DAOs, YattaDatabase, HiltWorkerFactory, ReadProgress migration |
| 2b | Metadata + cover extraction | Rich ComicMetadata, ComicInfoParser, FilenameParser, thumbnail extractor |
| 2c | Scan worker | LibraryScanWorker, LibraryRepository, ScanRepository |
| 2d | Library UI | LibraryScreen, SeriesDetailScreen, updated nav |

## Tasks

### Layer 1 — Dependencies & build config (sub-milestone 2a)

1. **Add `hilt-work` _and_ the AndroidX `hilt-compiler` to the version catalog.**
   `@HiltWorker` is **not** processed by Dagger's `com.google.dagger:hilt-android-compiler` (already
   wired). It is processed by the separate AndroidX artifact `androidx.hilt:hilt-compiler`, run via
   KSP. So two entries are needed, both at `1.2.0` (the current stable AndroidX Hilt version, and the
   same version already used for `hilt-navigation-compose`):
   - `androidx.hilt:hilt-work:1.2.0` — the `@HiltWorker` runtime (`HiltWorkerFactory`), wired as
     `implementation`. Catalog alias `androidx-hilt-work`.
   - `androidx.hilt:hilt-compiler:1.2.0` — the `@HiltWorker` annotation processor, wired as
     `ksp(...)` alongside the existing `ksp(libs.hilt.android.compiler)` and `ksp(libs.androidx.room.compiler)`.
     Catalog alias `androidx-hilt-compiler`.

   Run `assembleDebug`.

### Layer 2 — Room schema, DAOs, migrations (sub-milestone 2a)

2. **Wire `HiltWorkerFactory` in `YattaApplication`.**
   Implement `Configuration.Provider`; inject `HiltWorkerFactory` via `@Inject`; override
   `workManagerConfiguration` to return `Configuration.Builder().setWorkerFactory(factory).build()`.
   This was noted in the `YattaApplication` comment as the Phase-2 task.

3. **Define Room entities.**
   In `data/local/` (final shapes — `ReadProgress` is keyed by the `comicHash` string, per the
   Approach, so it never needs a `Comic.id` that may not exist yet):
   - `LibraryEntity(id: Long PK autoGenerate, rootUri: String UNIQUE, displayName: String, addedAt: Long)`
   - `SeriesEntity(id: Long PK autoGenerate, libraryId: Long FK→Library, name: String, nameKey: String, readingDirection: String?, coverComicId: Long?)`
     — `name` is display (original case); `nameKey` is the trimmed-lowercase identity. Index on
     `libraryId`; unique index on `(libraryId, nameKey)`.
   - `ComicEntity(id: Long PK autoGenerate, seriesId: Long FK→Series, fileUri: String UNIQUE, comicHash: String UNIQUE, format: String, pageCount: Int, coverThumbPath: String?, title: String?, seriesName: String?, issueNumber: Float?, addedAt: Long, updatedAt: Long, contentSignature: Long)`
     — `comicHash` is the `comicIdFor(uri)` value (32-char SHA-256 prefix), indexed UNIQUE so the
     reader's resume store and the scanned row agree on identity. `contentSignature` is the
     change-detection signal (renamed from `documentSize`): for archive/PDF files it is the document
     byte size; for a folder-comic it is the child-image count — both captured cheaply during
     enumeration (see task 13).
   - `ReadProgressEntity(comicHash: String PK, page: Int, readingMode: String, direction: String, fitMode: String, completed: Boolean, lastReadAt: Long)`
     — **no** `Comic.id` foreign key: progress is written by the reader keyed only on the hash, which
     exists whether or not a scan has linked the file to a `ComicEntity` yet. `completed` is written
     by the reader (authoritative — see Approach); `lastReadAt` is stamped by `save()`. Reading-status
     queries join `ComicEntity.comicHash = ReadProgressEntity.comicHash`.

   Declare FKs with `onDelete = CASCADE` and explicit `@Index` on every FK column (Room warns
   otherwise).

4. **Define DAOs.**
   - `LibraryDao`: insert, getAll (Flow), deleteById
   - `SeriesDao`: upsertSeries (matched on `(libraryId, nameKey)`), getSeriesForLibrary (Flow),
     getSeriesWithComics, setCoverComicId(seriesId, comicId)
   - `ComicDao`: upsertComic, getComicsForSeries (Flow), getComicByUri, getComicByHash,
     updateCoverThumb, getComicsByStatus — a `LEFT JOIN ReadProgress ON comicHash` where status is
     derived: no row or `page == 0` → unread; `completed` (or `page >= pageCount - 1`) → read; else
     in-progress (`pageCount` comes from `ComicEntity`, so no extra lookup)
   - `ReadProgressDao`: upsertProgress, getProgressByHash, deleteByHash (all keyed by `comicHash`)

5. **Create `YattaDatabase`.**
   `@Database(entities = [...], version = 1, exportSchema = true)`. Version 1, no migrations yet
   (fresh install) — but export the schema (`room.schemaLocation` arg in `build.gradle.kts`, schema
   dir checked in) so the explicit `Migration` objects the project mandates (never
   `fallbackToDestructiveMigration`) are testable from v1 onward. `@Provides @Singleton` in
   `DatabaseModule.kt` under `di/`.

6. **Add `completed` to `ComicSettings`, then implement `RoomComicSettingsStore`** (lazy DataStore
   fall-through).
   First extend the `ComicSettings` data class with `completed: Boolean = false` and have
   `ReaderViewModel` set it (`currentPage >= pageCount - 1`) wherever it builds `ComicSettings`
   (`persistSettings()` and the `onCleared()` final save). `DataStoreComicSettingsStore` round-trips
   the new field (default false on read) so the lazy migration carries it; `lastReadAt` is Room-only.

   `RoomComicSettingsStore` implements `ComicSettingsStore`; its existing `comicId: String` parameter
   **is** the `comicHash`. `load(comicId)`: check `ReadProgressDao.getProgressByHash(comicId)`; if
   found, map to `ComicSettings`; else fall through to `DataStoreComicSettingsStore.load(comicId)`
   and, if found, write it to Room (one-time lazy migration). `save(comicId, settings)`: upsert a
   `ReadProgressEntity` keyed by `comicId`, writing the five settings plus `completed` and stamping
   `lastReadAt = System.currentTimeMillis()` (no `Comic.id` needed — the scan links the file later by
   matching `comicHash`). Keep `DataStoreComicSettingsStore` as the injected fallback (don't delete
   it). Update `ReaderModule` to `@Binds` `RoomComicSettingsStore` as `ComicSettingsStore` instead of
   `DataStoreComicSettingsStore`.

   Run `assembleDebug`, `test` (the existing `ReaderViewModelTest` must still pass after the
   `ComicSettings` field is added).

### Layer 2 continued — Metadata & cover extraction (sub-milestone 2b)

7. **Expand `ComicMetadata`.**
   Add optional fields: `series: String?`, `issueNumber: Float?`, `volume: Int?`, `summary: String?`,
   `writer: String?`, `penciller: String?`. Additive — all nullable with no change to `ComicSource`
   contract. Run `assembleDebug`.

8. **Implement `ComicInfoParser`** (in `data/scan/`) **and wire it into the sources.**
   `fun parse(stream: InputStream): ComicMetadata?` — pure XML pull-parser (`XmlPullParser`/`Xml`,
   no DOM) over `ComicInfo.xml`. Maps `<Series>`, `<Number>`, `<Volume>`, `<Summary>`, `<Writer>`,
   `<Penciller>`, `<Manga>` (→ `ReadingDirection`) to the new fields. Returns null if the stream
   isn't a valid `<ComicInfo>` document.

   **Critical wiring (this is why the parser exists):** currently all three sources return a thin
   `ComicMetadata(pageCount, title)` and **nothing reads `ComicInfo.xml`**. The parser must be
   consumed, and "format-specific logic belongs behind `ComicSource`," so the *sources* call it
   inside `metadata()`:
   - `ZipComicSource.metadata()` / `FolderComicSource.metadata()`: locate a root `ComicInfo.xml`
     entry (case-insensitive), open its stream, run `ComicInfoParser`, merge over the thin fields.
   - `PdfComicSource.metadata()`: no `ComicInfo.xml`; keep title from PDF document info (rich
     fields stay null).

   This is **additive** to `ComicMetadata` (already designed that way) and does **not** change the
   `ComicSource` interface signature — `metadata()` simply returns richer data. The scan worker
   (task 13) then just calls `source.metadata()`; it does **not** need its own `ComicInfoParser`.

9. **Implement `FilenameParser`** (in `data/scan/`).
   `fun parse(filename: String): Pair<String, Float?>` — regex heuristic that strips trailing
   `vXX`, `#NNN`, `(YYYY)`, `- Issue NNN` suffixes to extract a series name and optional issue
   number. Pure Kotlin, no Android dependency.

10. **Implement `CoverThumbnailExtractor`** (in `data/scan/`).
    `suspend fun extractTo(source: ComicSource, comicId: String, destFile: File): Boolean` — calls
    `source.openPage(0)`; on `PageResult.Failed` returns false (missing/corrupt first page). On
    `Image`, the page bytes are now in the disk cache, so it reads the **cache file** via
    `cache.fileFor(comicId, 0)` (the `SubSamplingImageSource` exposes no public path — the cache file
    is the seam). It decodes with Android `BitmapFactory` in two passes: `inJustDecodeBounds = true`
    to read the real page size, then an `inSampleSize` computed to land just above the ~256-px target
    (a fixed `inSampleSize` can't, since pages range ~1000–2400 px wide), optional exact
    `createScaledBitmap` to 256 px, `compress(JPEG, 85)` to `destFile`.

    Dependencies: inject `PageExtractionCache` (to locate the page file) and the thumbnails dir
    (`@Provides` a `File(context.filesDir, "thumbs")`). It does **not** need `MemoryBudget`. This
    class is Android-coupled (`BitmapFactory`), so it lives in `data/scan/` and is exercised by an
    instrumented test, not a JVM unit test.

    Run `assembleDebug`, `test` (unit tests for 8, 9; instrumented test for 10 in task 23).

### Layer 3 — Repositories, worker, DI (sub-milestone 2c)

11. **Implement `LibraryRepository`** (in `data/`).
    `@Singleton`. Wraps `LibraryDao`, `SeriesDao`, `ComicDao`. Provides:
    - `addLibraryRoot(uri: Uri, displayName: String): Long`
    - `getLibraries(): Flow<List<Library>>` (model, not entity)
    - `getSeriesForLibrary(libraryId: Long): Flow<List<Series>>`
    - `getComicsForSeries(seriesId: Long): Flow<List<Comic>>`
    - `getComicByUri(uri: Uri): Comic?`
    - `upsertSeries(libraryId, name, direction?): Long` (computes `nameKey` from `name` internally)
    - `upsertComic(libraryId, seriesId, fileUri, format, pageCount, comicHash, title?, seriesName?,
      issueNumber?, contentSignature): Long`
    - `updateCoverThumb(comicId, path)`
    - `setSeriesCover(seriesId, comicId)`
    - `searchSeries(query: String): Flow<List<Series>>` (matches on `nameKey`)

12. **Implement `ScanRepository`** (in `data/`).
    `@Singleton`. Wraps WorkManager. `startScan(libraryId: Long, rootUri: Uri)` enqueues
    `LibraryScanWorker` with `KEEP` existing-work policy. `scanState(libraryId): Flow<ScanState>` —
    observes `WorkManager.getWorkInfosForUniqueWorkFlow` and maps `WorkInfo` to a
    `ScanState(running, progress, total, error?)` model.

13. **Implement `LibraryScanWorker`** (`@HiltWorker`, `CoroutineWorker`).
    Injected: `LibraryRepository`, `ComicSourceFactory`, `CoverThumbnailExtractor`, `FilenameParser`,
    `@ApplicationContext Context` (for the recursive `ContentResolver` walk), IoDispatcher.
    (No `ComicInfoParser` — the sources own that now, per task 8.)

    Algorithm (runs on `Dispatchers.IO`):
    a. Receive input: `libraryId: Long`, `rootUri: String`.
    b. Recursively enumerate the tree URI: a single `ContentResolver.query` per directory level on
       `DocumentsContract.buildChildDocumentsUriUsingTree`, projecting `COLUMN_DOCUMENT_ID`,
       `COLUMN_DISPLAY_NAME`, `COLUMN_MIME_TYPE`, and `COLUMN_SIZE` (so the change signal is captured
       in the same cursor pass). Apply the mixed-leaf classifier from the Approach to each directory →
       either recurse (grouping folder) or emit a comic candidate:
       - **Archive/PDF children** become `ComicInput.Archive` candidates; their `contentSignature` is
         the file's `COLUMN_SIZE`. **Do not trust MIME for format detection** — SAF reports CBZ
         inconsistently (often `application/octet-stream` or `application/zip`, rarely
         `application/x-cbz`); the engine already detects format by **magic bytes** (commit
         `8124e01`), so let `ComicSourceFactory.open()` be the source of truth.
       - **Image-bearing leaf directories** become `ComicInput.Folder` candidates (the whole folder
         is one comic; do not recurse into it); their `contentSignature` is the child-image count from
         that directory's cursor.
    c. For each candidate (`ComicInput` + its `contentSignature`):
       - Look up existing `ComicEntity` by URI; if `contentSignature` is unchanged, skip (folders use
         the image count — a coarse but cheap signal; good enough for a Phase-2 manual re-scan).
       - Otherwise: open via `ComicSourceFactory` (catch `UnsupportedComicFormatException` **and**
         other open failures, log, skip — one bad file must not fail the whole scan).
       - Call `source.metadata()` → rich fields (sources parse `ComicInfo.xml`); run `FilenameParser`
         on the display name as fallback for series name / issue number.
       - Compute `comicHash = comicIdFor(uri)`; upsert `ComicEntity` via `LibraryRepository.upsertComic(...)`.
       - Extract cover via `CoverThumbnailExtractor.extractTo(source, comicHash, thumbFile)` →
         `updateCoverThumb(...)`.
       - Close the source.
       - `setProgress(workDataOf("done" to done, "total" to total))`.
    d. After all comics: group by `nameKey` → upsert `SeriesEntity` rows (display `name` from the
       first-seen casing) and reparent comics. Then set each series' `coverComicId` to its
       lowest-`issueNumber` comic (nulls last; ties broken by display name) so the grid and detail
       have a deterministic cover.
    e. Return `Result.success()` on completion; `Result.failure()` only on fatal (non-per-file) errors.

14. **Update `DatabaseModule`** (in `di/`).
    Add `@Provides` for `LibraryDao`, `SeriesDao`, `ComicDao`, `ReadProgressDao` from the
    `YattaDatabase` instance already provided. Provide `LibraryRepository` and `ScanRepository`
    as `@Singleton`. Provide `CoverThumbnailExtractor`.

    Run `assembleDebug`, `test`.

### Layer 4 — Library UI (sub-milestone 2d)

15. **Model Layer: `Library`, `Series`, `Comic`, `ReadProgress`** (in `model/`).
    Domain models (non-entity) mapped from Room entities by the repositories. `ReadProgress` mirrors
    `ReadProgressEntity` but with typed enums. This is the model the UI sees.

16. **`LibraryViewModel`** (in `ui/library/`).
    `@HiltViewModel`. State: `LibraryUiState` sealed
    (`Loading | Empty | Loaded(series: List<SeriesWithProgress>, scanState: ScanState?)`).
    Events: `AddLibraryRoot(uri, displayName)`, `StartScan`, `SearchQueryChanged(query)`,
    `SortChanged(sort)`.
    On `AddLibraryRoot`: calls `LibraryRepository.addLibraryRoot(...)` then `ScanRepository.startScan(...)`.

17. **`SeriesDetailViewModel`** (in `ui/library/`).
    `@HiltViewModel`. Takes `seriesId` from nav args. State: `SeriesDetailUiState`
    (`Loading | Loaded(series: Series, comics: List<ComicWithProgress>)`).

18. **`LibraryScreen` + `LibraryScreenContent`** (in `ui/library/`).
    - `LibraryScreenContent`: `LazyVerticalGrid` (3 columns on expanded, 2 on medium) of
      `SeriesCoverCard` composables. Each card: cover image (Coil `AsyncImage` from `coverThumbPath`),
      series name, unread/in-progress badge. FAB or top-bar action to pick a new library root
      (`ACTION_OPEN_DOCUMENT_TREE`). Scan progress banner (linear progress + "Scanning X/Y comics…"
      text). Empty state with "Tap + to add your comics folder" call-to-action.
    - Search bar (collapsible in top app bar).
    - For now: tapping a series card navigates to series detail.

19. **`SeriesDetailScreen` + `SeriesDetailScreenContent`** (in `ui/library/`).
    - `SeriesDetailScreenContent`: large cover image (first comic's thumb), series name + blurb,
      vertical issue list (`LazyColumn`) with `ComicListItem` (cover thumb, issue title, reading
      progress percentage). "Continue reading" button → navigate to reader for the
      first unread/in-progress issue.
    - On tablet (expanded width), rendered in the right pane of
      `NavigableListDetailPaneScaffold` (library list on left, series detail on right).

20. **Update `YattaNavHost`** and `MainActivity`.
    - Start destination: `library` (replaces `home`).
    - Routes: `library`, `library/series/{seriesId}`, `reader?uri=…&isFolder=…` (unchanged).
    - `LibraryScreen` gets an `onSeriesTap(seriesId)` and `onComicTap(input)` callback.
    - `SeriesDetailScreen` gets an `onComicTap(input)` callback.
    - `HomeScreen` and the `ui/home/` package are **deleted**. The library screen builds in its own
      folder picker by reusing `ComicPicker`'s `OpenDocumentTree` launcher + `takePersistableUriPermission`
      logic (kept in a composable). `ComicPicker.kt` is deleted only once that logic has been migrated.

    Run `assembleDebug`.

### Layer 5 — Tests (all sub-milestones)

21. **`ComicInfoParserTest`** (JUnit 5, no Android): happy path (full XML), partial XML (missing
    fields → null), malformed XML → null, RTL (`<Manga>YesAndRightToLeft</Manga>`) → `ReadingDirection.RTL`.

22. **`FilenameParserTest`** (JUnit 5): standard patterns, already-clean names, edge cases
    (numbers-only, extension variations).

23. **DAO tests** (instrumented, in `androidTest/`, using `room-testing` in-memory DB): CRUD round-trips
    for each DAO, upsert semantics (no duplicate), FK cascade.

24. **`LibraryViewModelTest`** (JUnit 5, Turbine, MockK): Loading → Empty state when no libraries;
    `AddLibraryRoot` triggers scan; `SearchQueryChanged` filters series list; scan progress flows
    through.

    Run `test`.

## Dependencies

Two new dependencies need to be added (both AndroidX Hilt, both `1.2.0`):

| Artifact | Wiring | Purpose |
|----------|--------|---------|
| `androidx.hilt:hilt-work` | `implementation` | `@HiltWorker` runtime (`HiltWorkerFactory`) |
| `androidx.hilt:hilt-compiler` | `ksp` | Processes `@HiltWorker` — **separate from** Dagger's `hilt-android-compiler`, which does not |

`1.2.0` is the current stable AndroidX Hilt release (same line as the `hilt-navigation-compose`
`1.2.0` already in the catalog) and supports KSP. No other new libraries. Room, WorkManager,
DataStore, Coil, and Commons Compress are already in the catalog and wired in `build.gradle.kts`.

## Resolved decisions

These were settled before implementation; the tasks above reflect them.

1. **`ReadProgress` keying → by `comicHash` string** (not a `Comic.id: Long` FK). Progress is written
   by the reader keyed on the existing `comicIdFor` hash, which exists whether or not a scan has
   linked the file to a `ComicEntity`. A deliberate departure from the `ReadProgress(comicId: Long)`
   shape in the product plan's ER diagram.
2. **DataStore→Room progress migration → lazy fall-through.** On first open after the upgrade, if no
   Room row exists, read the DataStore value and write it to Room. No eager startup job.
3. **`ComicInfo.xml` parsing locus → inside the sources' `metadata()`** via the shared
   `ComicInfoParser`, keeping format logic behind `ComicSource`. The `ComicSource` interface
   signature is unchanged; only `ComicMetadata`'s field set grows (additive).
4. **Library is mixed → the scan treats both archive files and loose image folders as comic leaves**,
   via the per-directory classifier in the Approach (grouping folder → recurse; archive/PDF child →
   `Archive` comic; image-bearing leaf → `Folder` comic).
5. **Phase 2 supports a single library root.** Multi-root watched folders stay a Phase 5 item; the
   `Library` table still allows adding them cheaply later. A manual "Re-scan" button covers Phase 2.

## Verification

- `assembleDebug` succeeds after each task.
- `test` passes after each sub-milestone.
- Manual (2a): `ReaderViewModel` still resumes per-comic position after the DataStore→Room swap.
- Manual (2c): Point the app at a folder of 10–20 test CBZs; the scan completes and populates Room
  (verify with Android Studio Database Inspector).
- Manual (2d): The library screen shows a cover grid; tapping a series opens the detail pane; tapping
  a comic opens the reader at the correct page.
- Performance check (2c): Scan 500+ comics on the Tab S11. The ContentResolver walk is fast; the
  bottleneck is cover extraction — one `openPage(0)` + decode + JPEG per comic. Target < 60 s for an
  all-CBZ corpus; PDFs decode page 0 more slowly, so treat 60 s as a CBZ-corpus goal, not a hard cap
  across formats. Bound cover extraction with a small fixed concurrency (e.g. a 4-wide semaphore on
  `Dispatchers.IO`) so a large library doesn't thrash the heap or fd table.
