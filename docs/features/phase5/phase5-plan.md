---
type: plan
feature: phase5-breadth
status: planned
tags:
  - type/plan
  - status/planned
  - feature/phase5-breadth
---

# Phase 5 — Breadth & Power Features: Plan

**Phase 5** of `docs/comic-reader-android-plan.md`. Phases 0–4 built the reading core, the
library, the design language, and window adaptivity. This phase makes the app **feature-complete
as a local reader**: CBR/CB7/CBT format support, a real page-filter pipeline, library power
features (multi-root, collections, tags, full-text search, series overrides, backup/restore),
reader power features (bookmarks, per-series settings, volume-key paging, app lock), and the
metadata editor with `ComicInfo.xml` write-back. Optional Sub-milestone 5e adds S Pen support
for the Tab S11. The milestone is the **v1 we recommend shipping**.

---

## Context

### What's already in place (leverage points)

- `ArchiveFormat.kt` already recognises `Rar` and `SevenZip` via magic bytes (8 bytes, enough to
  distinguish RAR4 from RAR5: RAR4 = `52 61 72 21 1A 07 00`, RAR5 = `52 61 72 21 1A 07 01 00`).
  `ComicSourceFactory` throws `UnsupportedComicFormatException` for both with explicit "Phase 5"
  messages. TAR is not yet in `ArchiveFormat` — it needs adding.
- **Apache Commons Compress 1.28.0** is already in the catalog. Its `SevenZCompress` (7z) and
  `TarArchiveInputStream` / `TarFile` (TAR) streams are available with zero new dependencies.
  Commons Compress does **not** support RAR4/RAR5 reading (proprietary algorithm); junrar handles
  RAR4, and RAR5 is handled by detect-and-offer-convert (see 5a approach).
- `PageExtractionCache` and `BitmapDownscaler` (from the page-thumbnails work) are the decode
  plumbing Phase 5 builds on for format breadth and filter analysis.
- `ComicSettingsStore` (per-comic DataStore + Room pattern) is the model for `FilterSettingsStore`
  and the planned `SeriesSettingsStore`.
- Room DB is at **v1** with `LibraryEntity`, `SeriesEntity` (id, libraryId, name, nameKey,
  readingDirection, coverComicId), `ComicEntity`, and `ReadProgressEntity`. All Phase 5 schema
  additions build on this via explicit migrations — never `fallbackToDestructiveMigration`.
- `ui/library/LibraryViewModel.kt` already observes `getLibraries()` (all roots) but uses
  `firstOrNull()` — the multi-root support is one ViewModel + UI change away.
- The metadata editor / MangaDex fetch spec is detailed in [[metadata-fetch-plan]]. Phase 5d
  imports that scope verbatim as the fourth sub-milestone.

### Phase 4 deferrals landing here

- **Volume-key paging** (Phase 4 decision D8): opt-in reader setting, implemented via an Activity
  `dispatchKeyEvent` intercept (outside Compose's key pipeline).
- **Per-series settings persistence** (Phase 4 decision D2): reading mode, direction, fit are
  pinned per-series rather than resetting on every open.
- **Multiple library roots** (Phase 2 delta): ViewModel was simplified; the Room schema already
  supports it.

---

## Scope

### Sub-milestone 5a — Format breadth: CBR/CB7/CBT

**Included:**
- `RarComicSource`: junrar for RAR4 reading; distinguishes RAR4 from RAR5 at the byte level;
  throws `UnsupportedComicFormatException("RAR5")` for RAR5 files (handled by the convert-
  on-import flow or a clear user message).
- `SevenZipComicSource`: Commons Compress `SevenZFile` for CB7/7z; natural-sort image entries;
  same `PageExtractionCache` + `SubSamplingSourceFactory` wiring as `ZipComicSource`.
- `TarComicSource`: Commons Compress `TarFile` for CBT/TAR; same pattern.
- `ArchiveFormat.Tar` added to the enum + detection (TAR magic: `ustar` at offset 257, or GNU TAR
  / POSIX variant signatures); detection logic updated in `archiveFormatFromMagic` and
  `ComicSourceFactory.detectArchiveFormat` (fall through to TAR on `.cbt`/`.tar` extension if
  magic is ambiguous — TAR has no reliable leading magic, rely on extension after ZIP/RAR/7z fail).
- **Convert-on-import worker** (`ConvertComicWorker`, `@HiltWorker`): takes a list of SAF URIs of
  CBR (RAR4) / CB7 / CBT comics, extracts every image entry via the appropriate source, repacks
  as a CBZ in the app cache, then uses SAF write-back (the same `contentResolver.openOutputStream`
  path as `CbzMetadataWriter`) to replace the original. Runs in WorkManager; surfaces progress in
  the library via the scan-banner pattern. Offered (not mandatory) when a CBR/CB7/CBT is opened
  or scanned.
- `ComicSource` implementations for all three formats extend the factory dispatch; the reader UI
  never changes.
- Unit tests against generated archive fixtures (RAR4 via junrar test archives, 7z via Commons
  Compress test API, TAR via Apache TAR stream).

**Excluded:**
- **RAR5 reading**: RAR5 is proprietary; junrar's RAR5 support is incomplete. For v1, detect and
  offer "convert externally, then re-scan" rather than bundling native unrar. Noted as an open
  question (see §Open questions Q1).
- **CBR/CB7/CBT write-back** for `ComicInfo.xml`: those formats aren't the target of the metadata
  editor (Phase 5d covers CBZ only). Convert-on-import to CBZ solves the problem upstream.
- **EPUB comics**, **LZH**, **MOBI/AZW3**: out of scope for v1.

### Sub-milestone 5b — Page filter pipeline

**Included:**
- **`PageFilterSpec`** (sealed / data class in `model/`): grayscale (`Boolean`), sepia (`Boolean`),
  brightness (`Float` −1…1), contrast (`Float` −1…1), saturation (`Float` −1…1), denoise
  (`Float` 0…1 blur radius), sharpen (`Boolean`, AGSL-based), autoCrop (`Boolean`).
- **Color-matrix filters** (grayscale, sepia, brightness, contrast, saturation) applied as a
  combined `ColorFilter.colorMatrix(matrix)` via `Modifier.graphicsLayer { colorFilter = ... }`
  on the `PageImageSurface` composable. Single matrix composition — no per-filter Modifier chain.
- **Denoise** via `Modifier.graphicsLayer { renderEffect = BlurEffect(radius, CLAMP) }`. API 31+
  (available at min SDK 34); `BlurEffect` is `androidx.compose.ui.graphics.BlurEffect`.
- **Sharpen** via `RuntimeShader` (AGSL Laplacian unsharp-mask kernel). API 33+ (available at
  min SDK 34). Applied via `Modifier.graphicsLayer { renderEffect = createChainEffect(blur, orig) }`
  or via a `RuntimeShaderBrush` drawn over the page. The sharpen AGSL shader is a compile-once
  `RuntimeShader` object held in a `@Singleton`.
- **Auto-crop**: analyzes the page bitmap at decode time (from `PageExtractionCache`) for the
  bounding box of non-white/non-black content; stores normalized `CropBounds(l, t, r, b)` keyed
  by `(comicId, pageIndex)` in a small in-memory (or disk) bounds cache. Applied by adjusting
  telephoto's `alignment` and `contentScale` to zoom/clip to the bounds. Computed once per page
  per comic; invalidated when the cache entry is evicted.
- **`FilterSettingsStore`**: DataStore (`Preferences DataStore`, file name `filter_settings`),
  keyed by `comicId` (same key pattern as `ComicSettingsStore`). Global defaults (`ALL_COMICS`
  key) plus per-comic overrides; `load()` falls back to global defaults when no per-comic override
  exists. Interface + `DataStoreFilterSettingsStore` impl; bound in `ReaderModule`.
- **`ReaderUiState.Loaded`** gains `filterSpec: PageFilterSpec`; `ReaderEvent.SetFilter(spec)`
  updates it and persists via `FilterSettingsStore`.
- **Filter sheet in reader chrome**: a `ModalBottomSheet` (or `HorizontalDivider`-segmented bottom
  panel) opened from a filter icon in the top bar. Sliders for brightness/contrast/saturation/
  denoise, toggles for grayscale/sepia/sharpen/autoCrop, a reset button. Dismiss saves.
- Unit tests: `PageFilterSpec` → `ColorMatrix` correctness (known matrix values); `FilterSettingsStore`
  round-trip; ViewModel state for `SetFilter`.

**Excluded:**
- **De-moiré filter**: requires frequency analysis or custom convolution beyond what AGSL can
  express cheaply. Deferred — listed in §2 market analysis as a Panels differentiator but not
  essential for v1.
- **Baking filters into the extraction cache**: re-encoding page images is lossy and bloats the
  cache. All filters are composable post-process Modifiers — no cache invalidation on filter change.
- **Per-library or global-only filter settings**: per-comic override on global defaults is the
  right granularity for a v1 filter UX. Per-series overrides can layer in a later update.

### Sub-milestone 5c — Library power features

**Included:**
- **Multiple watched roots**: update `LibraryViewModel` to observe all `getLibraries()` flows (not
  `firstOrNull()`); `LibraryScreenContent` gains a root-chooser or unified view. `LibraryScanWorker`
  runs once per enqueued root (already correct); `ScanRepository` can enqueue N workers. Add a
  "Remove root" action in library settings.
- **Collections** (user-defined groups): `CollectionEntity(id, name, iconName?, color?)`;
  `CollectionComicCrossRef(collectionId, comicHash)` many-to-many. CRUD in `LibraryRepository`.
  UI: a "Collections" rail on the library home, a collection-picker sheet from the comic/series
  context menu, a collection detail screen (reuses the series detail layout). Collections ship
  without syncing (local only).
- **Tags**: `TagEntity(id, name)` (library-wide flat namespace); `ComicTagCrossRef(comicHash, tagId)`
  many-to-many. Tags are sourced from `ComicInfo.xml` `<Genre>` and `<Tags>` fields on import
  (already parsed) **and** user-created. Filter chip UI on the library search/filter sheet.
- **Series metadata overrides**: add to `SeriesEntity` (Room migration): `sort_name TEXT`,
  `custom_color INT`, `custom_cover_uri TEXT`, `reading_mode_override TEXT`, `fit_mode_override TEXT`.
  Edit via a "Series settings" sheet on the series detail screen. `sort_name` is used as the
  sort key for title-sorted library views. `custom_color` overrides the palette-extracted color.
- **Per-series settings** (Phase 4 D2 deferral): `SeriesSettingsStore` (Preferences DataStore,
  file `series_settings`, keyed by `seriesId`). Stores reading mode, direction, fit. On comic open:
  load series settings first, fall back to per-comic settings, fall back to defaults. On explicit
  user change: save to per-comic and promote to series (prompt "apply to all issues?"). This is
  separate from the `reading_mode_override` column in `SeriesEntity` which is the initial default
  shown in series settings UI; the DataStore entry is the live preference.
- **Full-text search** (FTS5 in Room): `@Fts5` virtual table over `series_name`, `title`,
  `writer`, `penciller`, `summary` fields. `LibraryDao.searchComics(query)` uses FTS5 `MATCH`.
  The existing `DockedSearchBar` in `LibraryScreenContent` is wired to this query instead of the
  current in-memory filter. FTS5 is built into Android's SQLite (no extra dependency).
- **Duplicate detection**: flag comics where `(series_name, issue_number)` pair appears more than
  once in Room. `SeriesDao` query for duplicate pairs. A "Duplicates" filter option in the library
  filter sheet; tapping shows both copies with a "Remove from library" action (does **not** delete
  the file).
- **Backup/restore**: `BackupRepository` in `data/`. 
  - *Backup*: WAL checkpoint (`PRAGMA wal_checkpoint(FULL)`), copy `yatta.db` + `comic_settings`
    DataStore + `filter_settings` DataStore + `series_settings` DataStore to a ZIP via SAF
    `ACTION_CREATE_DOCUMENT`. The ZIP also bundles a JSON manifest with app version + DB schema
    version for restore validation.
  - *Restore*: SAF `ACTION_OPEN_DOCUMENT` picks a `.yattabak` ZIP; validates manifest; copies the
    DB file and DataStore files into the app data directory; restarts the process
    (`Process.killProcess(Process.myPid())`) so Room re-initialises cleanly.
  - A "Backup & restore" screen in Settings; the backup flow runs inline (small data, no Worker
    needed); restore warns the user that the app will restart.
- Room migration v1 → v2: all Phase 5c+5d additions combined (see Room schema changes below).
- Unit tests: duplicate detection query; `SeriesSettingsStore` round-trip; collection CRUD.

**Excluded:**
- **Automatic cloud sync or iCloud-equivalent**: local ZIP backup only for v1 (Phase 7 adds
  cloud/OPDS/server sync).
- **Custom collection icons from the filesystem**: only a predefined emoji/icon set for v1.
- **Reading-list import** (e.g., Mihon JSON backup): out of scope. We produce our own backup
  format, not cross-app compatibility.

### Sub-milestone 5d — Reader power features + metadata editor

**Included:**
- **Bookmarks**: `BookmarkEntity(id, comicHash, pageIndex, label TEXT?, createdAt LONG)` in Room
  (part of the v1→v2 migration). `BookmarkRepository` for CRUD. Bookmark icon in the reader
  top-bar (filled when the current page is bookmarked, tap to toggle). A "Bookmarks" sheet
  (bottom sheet or slide-in panel) listing all bookmarks in the open comic with tap-to-seek.
  `SeriesDetailScreen` aggregates bookmarks count. `ReaderUiState.Loaded` gains `bookmarked:
  Boolean` for the current page. No limit on bookmarks per comic.
- **Volume-key paging** (Phase 4 decision D8): opt-in in Settings → Reader. Uses
  `Activity.dispatchKeyEvent` intercept in `MainActivity` — outside Compose's key pipeline, since
  `onPreviewKeyEvent` doesn't reliably receive hardware volume events. When enabled:
  `KEYCODE_VOLUME_DOWN` = next page, `KEYCODE_VOLUME_UP` = previous page; the event is consumed
  (doesn't trigger system volume change). The reader must be the foreground top destination for
  the intercept to fire (guarded by `navController.currentDestination`).
- **App lock / incognito reading**: a "App lock" toggle in Settings. When enabled, a lock screen
  composable (wrapping `YattaNavHost` in `MainActivity`) shows on `Lifecycle.Event.ON_RESUME` if
  the session has been locked. Uses `BiometricPrompt` (fingerprint / face / device credential) for
  unlock. Lock state is in-memory only (a `StateFlow<Boolean>` in a `LockViewModel`); it resets
  (re-locks) when the app goes to background (`Lifecycle.Event.ON_STOP`). "Incognito mode" is a
  second toggle that suppresses `ReadProgress` writes and hides the current comic from the
  "Continue reading" rail — nothing is persisted while active. Neither feature stores PII
  (biometric data is OS-handled; incognito leaves no trace).
- **`BiometricPrompt` dependency**: `androidx.biometric:biometric:1.2.0-alpha05` (or latest stable
  at implementation time; verify against min SDK 34). Only needed for the app lock feature; guarded
  by the feature toggle — no biometric prompt is shown if app lock is disabled.
- **Metadata editor + MangaDex auto-fetch**: this is the full scope of [[metadata-fetch-plan]]
  (Phases 4a–4e in that doc). It ships here as Phase 5d. Key items: MangaDex network client
  (Retrofit + kotlinx.serialization), `MetadataProvider` interface, search & match review UI,
  `ComicInfo.xml` write-back (`CbzMetadataWriter` via Commons Compress + SAF write permission
  upgrade), `MetadataWriteWorker`, Room migration (mangadex_id etc. on SeriesEntity — folded
  into the v1→v2 migration), and the manual editor correction layer. See [[metadata-fetch-plan]]
  for the full implementation spec.
- Unit tests: `BookmarkRepository` CRUD (Turbine + MockK); `LockViewModel` state (lock/unlock/
  background transition); `keyInterceptEnabled` guard for volume-key in `MainActivity`.

**Excluded:**
- **Panel-by-panel guided reading** (§7 "nice-to-have"): requires panel detection (computer vision
  or manual annotation), too complex for v1.
- **Annotations (drawing on pages)**: moved to optional 5e (S Pen) — not a general-purpose feature.
- **Cross-device reading progress sync**: Phase 7 (connectivity).

### Sub-milestone 5e — S Pen annotation (optional)

*This sub-milestone is explicitly optional (see §1a S Pen note in the plan). It can be skipped
entirely without affecting the v1 milestone, and added as a 1.x update after ship.*

**Included:**
- **Annotation overlay composable** (`AnnotationCanvas`): a transparent `Canvas` Composable
  overlaid on each `ReaderPage`; visible in an "annotate" mode toggled from the reader chrome.
  Captures `PointerType.Stylus` events from `Modifier.pointerInput` (ink path drawing with
  pressure, tilt). Non-stylus touches in annotate mode pan/zoom as usual (Compose pointer
  coalescing handles this via `pointerType` filter). Pen strokes are stored as a list of
  normalized `Offset` points per stroke.
- **`AnnotationEntity`(id, comicHash, pageIndex, strokesJson TEXT, createdAt, updatedAt)**: Room
  entity added in a separate **v2 → v3 migration** (keeps 5e additions isolated and skippable).
  `strokesJson` is a `kotlinx.serialization` JSON array of `{offsets: [{x,y,pressure}…], color,
  widthPx}` per stroke. `AnnotationRepository` for CRUD. An indicator icon (pencil badge) on
  annotated pages in `PageSelector` thumbnails.
- **Hover preview**: `Modifier.pointerInput` detects `PointerType.Stylus` with `isHovered` during
  `AwaitPointerEventScope.awaitPointerEvent`. Over a cover card in the library grid, shows a
  `Popup` with the full-resolution cover + title. Over a page thumbnail in `PageSelector`, shows
  the page. The hover popup follows the stylus position with a small offset.
- **Region-select zoom**: long-press + drag with the stylus draws a selection rectangle on the
  page. On release, telephoto's `ZoomableState` is programmatically animated to center and fill
  the selected region (`zoomableState.animateTo(scale, offset)`). The gesture is distinguished
  from an ink stroke by duration (long-press threshold) and can be cancelled with a two-finger
  touch.
- No Bluetooth S Pen button handling (the included Tab S11 S Pen has no Bluetooth button per §1a).

**Excluded from 5e:**
- **Text recognition / OCR** on selected regions: out of scope.
- **Annotation export to PDF**: out of scope for v1.

---

## Architecture

### 5a: ComicSource factory dispatch

The factory expansion is straightforward:

```
reader/source/
├── ZipComicSource.kt     (Phase 1, unchanged)
├── FolderComicSource.kt  (Phase 1, unchanged)
├── PdfComicSource.kt     (Phase 1, unchanged)
├── RarComicSource.kt     (5a — junrar; throws on RAR5)
├── SevenZipComicSource.kt (5a — Commons Compress SevenZ)
└── TarComicSource.kt     (5a — Commons Compress TAR)

reader/ArchiveFormat.kt   → add Tar variant; split Rar → Rar4 / Rar5 or detect in factory
data/scan/ConvertComicWorker.kt  (5a — WorkManager CBR/CB7/CBT → CBZ)
```

The `ComicSourceFactory.openArchive` dispatch gains three new arms (Rar4, SevenZip, Tar) and a
`Rar5` arm that throws with a "convert externally" message. CBR/CB7/CBT formats open the same
page-image path as ZIP; the only difference is the archive extraction library.

**RAR4 vs RAR5 discrimination** (at the byte level, since both open with `Rar!`): extend the
`archiveFormatFromMagic` to check bytes 4–7 (already read, since `MAGIC_BYTE_COUNT = 8`):
- `52 61 72 21 1A 07 00` → `ArchiveFormat.Rar` (RAR 1.5–4.x, readable by junrar)
- `52 61 72 21 1A 07 01 00` → new `ArchiveFormat.Rar5` (unreadable, offer convert)

**TAR detection**: TAR has no reliable leading magic. Strategy:
1. Try magic bytes first (ZIP/RAR/7z/PDF covers the common cases).
2. If unrecognised, fall through to extension: `.cbt` / `.tar` → `ArchiveFormat.Tar`.
3. If extension is also unrecognised, treat as ZIP (current behaviour), letting ZipComicSource
   throw an appropriate error.

**`ConvertComicWorker`**: opens the source via the relevant `ComicSource`, iterates all pages
with `openPage(index)`, extracts the raw bytes from `PageExtractionCache.fileFor(comicId, index)`
(bypassing the bitmap decode to get the original compressed image bytes), and repacks into a new
`ZipArchiveOutputStream` in app cache — exactly the same raw-copy path as `CbzMetadataWriter`.
No re-encoding; the original image bytes are preserved. The worker then SAF-writes the CBZ back
over the original URI and triggers a re-scan of the affected root. The scan's content-signature
change detection will update the Room entry; `comicHash` remains URI-derived and unchanged.

### 5b: Page filter layer (no cache impact)

All filters are applied **above telephoto** as Compose Modifier chains on `PageImageSurface`. This
is the correct layer: filters are viewport transforms on the rendered image, not mutations of the
decoded source. Nothing in `PageExtractionCache` changes.

```
PageImageSurface (in ReaderPage.kt)
  └─ Modifier.graphicsLayer {
       colorFilter = filterSpec.toColorFilter()   // ColorMatrix — single combined pass
       renderEffect = filterSpec.toRenderEffect() // BlurEffect + optional RuntimeShader chain
     }
     └─ SubSamplingImage(state, source, ...)
```

`PageFilterSpec.toColorFilter()` combines brightness, contrast, saturation, grayscale, and sepia
into a single `ColorMatrix` multiplication. The matrices are well-known (standard luminance
weights for grayscale; sepia = grayscale + warm tint; contrast = scale about 0.5; brightness =
offset; saturation = lerp grayscale↔identity). Combining them avoids multiple GPU passes.

`PageFilterSpec.toRenderEffect()` chains effects: if denoise > 0 → `BlurEffect(radius × 6f)`;
if sharpen → chain with a `RuntimeShader` (AGSL unsharp-mask); neither → null. The sharpen shader
is a compile-once `@Singleton` (`RuntimeShader(AGSL_SHARPEN_SOURCE)`) — AGSL compilation is
expensive (~50 ms); compiling at injection time amortises the cost.

**Auto-crop analysis**: on the first `openPage()` call, if `filterSpec.autoCrop = true`, run a
fast `BitmapDownscaler`-scaled analysis on the extracted page bitmap (at 128px width for speed)
to find the content bounding box (min/max non-background row/column). Store as `CropBounds` in a
small in-memory `LruCache<String, CropBounds>` keyed by `"${comicId}_${pageIndex}"`. Apply in the
composable via telephoto's `alignment` and a cropped `contentScale` calculation. The bounds cache
is not persisted (cheap to recompute on next open).

### 5c: Room schema additions (v1 → v2)

Single explicit migration combining all 5c + 5d Room changes (bookmarks, collections, tags,
series overrides, metadata editor fields). The 5e `AnnotationEntity` uses a separate v2 → v3
migration so it can be skipped if 5e is not built.

**`SeriesEntity` additions** (alter table):
```sql
ALTER TABLE series ADD COLUMN sort_name TEXT;
ALTER TABLE series ADD COLUMN custom_color INTEGER;
ALTER TABLE series ADD COLUMN custom_cover_uri TEXT;
ALTER TABLE series ADD COLUMN reading_mode_override TEXT;
ALTER TABLE series ADD COLUMN fit_mode_override TEXT;
ALTER TABLE series ADD COLUMN mangadex_id TEXT;
ALTER TABLE series ADD COLUMN metadata_source TEXT;
ALTER TABLE series ADD COLUMN summary TEXT;
ALTER TABLE series ADD COLUMN status TEXT;
```

**New tables** (CREATE TABLE):
```sql
CREATE TABLE IF NOT EXISTS bookmarks (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    comic_hash TEXT NOT NULL,
    page_index INTEGER NOT NULL,
    label TEXT,
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_bookmarks_hash ON bookmarks(comic_hash);

CREATE TABLE IF NOT EXISTS collections (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    icon_name TEXT,
    color INTEGER
);

CREATE TABLE IF NOT EXISTS collection_comic_xref (
    collection_id INTEGER NOT NULL,
    comic_hash TEXT NOT NULL,
    PRIMARY KEY(collection_id, comic_hash)
);

CREATE TABLE IF NOT EXISTS tags (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE COLLATE NOCASE
);

CREATE TABLE IF NOT EXISTS comic_tag_xref (
    comic_hash TEXT NOT NULL,
    tag_id INTEGER NOT NULL,
    PRIMARY KEY(comic_hash, tag_id)
);
```

**FTS5 virtual table** (CREATE VIRTUAL TABLE):
```sql
CREATE VIRTUAL TABLE IF NOT EXISTS comics_fts
USING fts5(
    series_name,
    title,
    writer,
    penciller,
    summary,
    content='comics',
    content_rowid='id'
);
```

The FTS table uses an **external content table** (`content='comics'`) so it does not duplicate
data. It must be kept in sync via triggers (or rebuilt on demand). For v1, rebuild the FTS index
on every scan completion (`INSERT INTO comics_fts(comics_fts) VALUES('rebuild')`). Triggers can
be added later for incremental sync.

### 5d: Per-series settings store

`SeriesSettingsStore` (Preferences DataStore, file `series_settings`): mirrors `ComicSettingsStore`
but keyed by `seriesId` (Long). Stores: `readingMode`, `direction`, `fitMode`. On `open()` in
`ReaderViewModel`:

```
1. Load per-comic settings (existing ComicSettingsStore path)
2. If no per-comic settings → load series settings → use as initial
3. If no series settings → window-derived defaults (Phase 4 logic)
```

On manual `SetReadingMode` / `SetDirection` / `SetFitMode`:
- Save to per-comic (as today)
- If the user accepts a "Apply to all issues in series?" prompt (optional, shown once per series) →
  save to `SeriesSettingsStore` too

The series-level override columns in `SeriesEntity` (see 5c migration) serve as the **initial
displayed default** in the Series Settings UI sheet, not as the live runtime preference. The live
preference is the DataStore entry. This avoids coupling every page-read to a Room query.

### 5e: Annotation architecture (optional)

Annotations sit above the telephoto layer as a transparent `Canvas` composable with absolute
`fillMaxSize()` matching the page bounds. In annotate mode, `Modifier.pointerInput` filters to
`PointerType.Stylus` events only; other pointer types pass through to telephoto's zoomable
modifier. This achieves simultaneous stylus inking and touch panning/zooming without mode conflict.

The stroke model is a simple `List<AnnotationStroke>` where each stroke is a `List<StrokePoint>
(x: Float, y: Float, pressure: Float)` in page-normalized coordinates (0…1). Normalization makes
strokes resolution-independent (correct at any zoom or page size). Serialization to JSON via
kotlinx.serialization is one line per stroke. Stored in `AnnotationEntity.strokesJson`; loaded
into a `AnnotationViewModel` on comic open.

---

## Room schema changes

| Migration | From → To | Changes |
|---|---|---|
| **Phase 5c/5d combined** | v1 → v2 | ALTER TABLE series (9 new columns); CREATE TABLE bookmarks, collections, collection_comic_xref, tags, comic_tag_xref; CREATE VIRTUAL TABLE comics_fts |
| **Phase 5e (optional)** | v2 → v3 | CREATE TABLE annotations(id, comic_hash, page_index, strokes_json, created_at, updated_at) |

Both migrations are implemented as `Migration(from, to)` objects and added to `YattaDatabase`'s
`addMigrations(...)` list. Never `fallbackToDestructiveMigration`. Schema exported at each version
(`room.schemaLocation` is already set in `app/build.gradle.kts` KSP args). The Room migration
test harness (`MigrationTestHelper`) must cover the v1→v2 migration.

---

## Tasks

All sub-milestones follow the [[process]] incremental-layer pattern (`assembleDebug` after each
task, `ktlintCheck` + `test` clean at each sub-milestone boundary).

### Sub-milestone 5a — Format breadth

**5a-1 — RAR4 source (junrar)**
1. Add `junrar` to `gradle/libs.versions.toml` (verify latest stable against AGP 9 / min SDK 34).
2. Extend `ArchiveFormat` with `Rar5`; update `archiveFormatFromMagic` to discriminate RAR4 vs
   RAR5 using bytes 4–6 (8 bytes already read). Add `Tar` variant with extension-based detection.
3. Implement `RarComicSource` (junrar `Archive` + natural-sort `FileHeader` entries; same cache +
   sourceFactory + ioDispatcher injection pattern as `ZipComicSource`). Throws
   `UnsupportedComicFormatException("RAR5 not supported — convert to CBZ first")` for `Rar5`.
4. Wire into `ComicSourceFactory.openArchive`; unit tests against a junrar-built RAR4 test archive
   (image entries, natural sort, `ComicInfo.xml` parsing). `assembleDebug`.

**5a-2 — CB7 and CBT sources**
5. Implement `SevenZipComicSource` (Commons Compress `SevenZFile`; walk entries via `getNextEntry`;
   natural sort; same cache + sourceFactory pattern). No new dependency — Commons Compress 1.28.0
   is already in the catalog.
6. Implement `TarComicSource` (Commons Compress `TarFile` for random-access; natural sort; same
   pattern). Add extension-based TAR detection to `detectArchiveFormat` (`.cbt` / `.tar`).
7. Wire both into factory; unit tests. `assembleDebug`.

**5a-3 — Convert-on-import worker**
8. Implement `ConvertComicWorker` (`@HiltWorker`, `CoroutineWorker`): accepts `comicUri` +
   `sourceFormat` as WorkData; opens the archive source, extracts page bytes (via the extraction
   cache's raw file path), packs into a CBZ in app cache, writes back via SAF `openOutputStream`,
   triggers a partial re-scan of the containing folder. Progress via `setProgress(WorkInfo.State)`.
9. Add "Convert to CBZ" action to the reader error screen (shown for RAR5 / unsupported files) and
   as a context menu action on CBR/CB7/CBT covers in the library grid. Uses `WorkManager.enqueue`
   with a unique work name per URI. Surfaces progress via `ScanRepository`-style `WorkInfo` flow.
10. `ktlintCheck` + `test` clean; write RarComicSource + SevenZipComicSource unit tests against
    fixture archives (verify natural sort, image-only entries, ComicInfo.xml).

### Sub-milestone 5b — Page filters

**5b-1 — Model + store**
11. Add `model/PageFilterSpec.kt` (data class with all filter fields + default = identity/off).
12. Implement `FilterSettingsStore` interface + `DataStoreFilterSettingsStore` (Preferences
    DataStore, file `filter_settings`; read global + per-comic; fall through from per-comic →
    global). Bind in `ReaderModule`. `assembleDebug`.

**5b-2 — ColorMatrix + RenderEffect**
13. `PageFilterSpec.toColorFilter(): ColorFilter?` (pure, unit-testable: grayscale, sepia,
    brightness, contrast, saturation — combined into one `ColorMatrix`). Unit tests for known
    matrix values (grayscale identity channel, sepia warm-tint, neutral pass-through).
14. `PageFilterSpec.toRenderEffect(): RenderEffect?` (denoise = `BlurEffect`; sharpen = compile-
    once `RuntimeShader` + chain; neither = null). Compile the AGSL shader once at module init
    (no runtime compilation in hot paths).
15. Apply both in `PageImageSurface` via `Modifier.graphicsLayer { colorFilter = ...; renderEffect
    = ... }`. Verify in the app: open a comic, enable grayscale → page renders in grayscale; no
    cache invalidation. `assembleDebug`.

**5b-3 — Auto-crop**
16. Implement `CropBoundsAnalyzer.kt` (pure): takes a 128-px-wide `Bitmap`, returns
    `CropBounds(left, top, right, bottom)` normalized 0f–1f. Uses column/row scan for non-
    background pixels (threshold: luminance > 0.98 = white; < 0.02 = black). Pure unit test:
    known 128×128 bitmap with a centred black rectangle → bounds match the rectangle.
17. Wire into `ReaderPage.kt`: when `filterSpec.autoCrop = true`, analyze after first page load;
    cache in an in-memory `LruCache<String, CropBounds>(pageCount)`; apply via telephoto alignment
    + content-area inset. `assembleDebug`.

**5b-4 — Filter sheet UI + ViewModel wiring**
18. `ReaderUiState.Loaded` gains `filterSpec`; `ReaderEvent.SetFilter(spec)` updates it +
    persists. Load on open from `FilterSettingsStore`. ViewModel state tests (Turbine).
19. `FilterSheet` composable (bottom sheet): sliders for brightness/contrast/saturation/denoise,
    toggle rows for grayscale/sepia/sharpen/autoCrop, reset button. Opens via filter icon in
    `ReaderChrome` top bar. `assembleDebug`.
20. `ktlintCheck` + `test` clean.

### Sub-milestone 5c — Library power features

**5c-1 — Room migration v1 → v2 + FTS5**
21. Implement `Migration(1, 2)` with all SQL from the schema changes section above (SeriesEntity
    columns + 5 new tables + FTS5 virtual table). Write the Room migration test (using
    `MigrationTestHelper`). Bump `YattaDatabase` to version 2. `assembleDebug` + `test`.

**5c-2 — Multiple roots + duplicate detection**
22. Remove `firstOrNull()` from `LibraryViewModel`; update `LibraryUiState` and
    `LibraryScreenContent` to display all library roots (grouped header or tab switcher; the simplest
    V1 is a flat union of all series). Add "Remove root" confirmation dialog + `LibraryRepository`
    `removeLibrary(id)`. Re-scan continues to work per-root.
23. Add `SeriesDao.findDuplicatePairs()` (SQL: GROUP BY series_name, issue_number HAVING COUNT > 1).
    "Duplicates" filter chip in `LibraryScreenContent` filter sheet. `assembleDebug`.

**5c-3 — Collections + Tags**
24. Add `CollectionEntity`, `CollectionComicCrossRef`, `TagEntity`, `ComicTagCrossRef` Room entities
    + DAOs (`CollectionDao`, `TagDao`). `LibraryRepository` gains collection + tag CRUD.
25. Collections UI: a "Collections" section on library home (reuse `CoverRail`); a "Add to
    collection" context-menu sheet (multi-select checkboxes) on series/comic long-press;
    `CollectionDetailScreen` (series-detail layout variant). Tags: filter chips on the search
    sheet. `assembleDebug`.

**5c-4 — Series overrides + per-series settings**
26. Update `SeriesEntity.kt` (new columns already in Room, just add Kotlin fields). Map in
    `LibraryRepository` `Series` domain model. `SeriesDetailScreen` gains a "Series settings"
    sheet: sort name field, color picker (wheel or predefined palette), custom cover picker (SAF
    image), reading mode / fit mode dropdowns. These write to `SeriesEntity` via `LibraryRepository`.
27. Implement `SeriesSettingsStore` (Preferences DataStore, file `series_settings`, keyed by
    seriesId string). Load cascade in `ReaderViewModel.open()`: per-comic → per-series → Phase 4
    window-derived default. "Apply to series?" prompt on manual mode change (one-time, remembered
    per series in `SeriesSettingsStore`). `assembleDebug`.

**5c-5 — FTS5 search + backup/restore**
28. Wire `LibraryDao.searchComics(query: String)` to the FTS5 `comics_fts MATCH` query +
    JOIN with `comics` table. Rebuild FTS after each scan (`INSERT INTO comics_fts(comics_fts)
    VALUES('rebuild')` at the end of `LibraryScanWorker`). `DockedSearchBar` in
    `LibraryScreenContent` calls this query; remove the current in-memory filter for search.
29. Implement `BackupRepository` (WAL checkpoint + ZIP via `ZipOutputStream` over SAF) + a
    "Backup & restore" settings screen (`BackupSettingsScreen`). Restore: validate manifest,
    close Room (Room.close() on the database instance — requires exposing it from `DatabaseModule`
    or using a `SessionManager` singleton), copy files, `Process.killProcess`. `assembleDebug`.
30. `ktlintCheck` + `test` clean; FTS5 query test.

### Sub-milestone 5d — Reader power + metadata editor

**5d-1 — Bookmarks**
31. Add `BookmarkEntity`, `BookmarkDao`; `BookmarkRepository` (CRUD + `getForComic(comicHash)`
    Flow). `ReaderUiState.Loaded` gains `bookmarked: Boolean` for current page. `ReaderEvent
    .ToggleBookmark` updates state + persists. Bookmark icon in `ReaderChrome` top bar (filled
    when bookmarked). `assembleDebug`.
32. `BookmarkSheet` (bottom sheet): list of bookmarks for the open comic, tap to seek, swipe-to-
    delete. Badge count on series detail. `assembleDebug`.

**5d-2 — Volume-key paging + incognito**
33. Add a "Volume keys for paging" `Boolean` preference to `PreferencesRepository` (DataStore).
    Settings → Reader toggle. In `MainActivity`, override `dispatchKeyEvent`: if the preference
    is enabled **and** the current nav destination is the reader, intercept `KEYCODE_VOLUME_DOWN`
    (next) / `KEYCODE_VOLUME_UP` (prev) and emit an event to `ReaderViewModel` via a
    shared `MutableSharedFlow<ReaderKeyAction>` (`@Singleton`). `assembleDebug`.
34. Incognito mode toggle in the reader chrome (or reader settings sheet): `ReaderViewModel`
    `incognitoActive: Boolean` flag. When active, skip `settingsStore.save()` in `persistSettings`
    and skip `ReadProgressDao.upsert` in `RoomComicSettingsStore.save`. No UI change beyond the
    toggle icon. `assembleDebug`.

**5d-3 — App lock**
35. Add "App lock" `Boolean` to `PreferencesRepository`. Implement `LockViewModel` (`@HiltViewModel`,
    `@Singleton` scope): `locked: StateFlow<Boolean>` — starts true if app lock is enabled in
    prefs; set to false on successful biometric auth; set back to true on `ON_STOP` lifecycle
    event. `LockScreen` composable: shows lock icon + "Unlock" button; taps launch `BiometricPrompt`
    (`BiometricManager.from(context).canAuthenticate(...)` check first). `MainActivity` wraps
    `YattaNavHost` with a `LockScreen` gate keyed on `LockViewModel.locked`. `assembleDebug`.

**5d-4 — Metadata editor + MangaDex fetch (full [[metadata-fetch-plan]] scope)**
36–50. Implement Phases 4a–4e from [[metadata-fetch-plan]] verbatim (network layer, search UI,
    volume matcher, write-back engine, Room reconcile, manual editor). The Room migration for
    `mangadex_id` etc. was already included in the v1→v2 migration from 5c-1. The SAF write
    permission upgrade is also required here (update the library root picker to take
    `FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION`; detect and re-prompt for
    read-only grants). See [[metadata-fetch-plan]] for the full task breakdown.

**5d-5 — Quality + wrapup**
51. `ktlintCheck` + `test` clean across all 5d code. Verify no regressions in Phase 3.5/4 reader
    surfaces. Write design doc `phase5-design.md`.

### Sub-milestone 5e — S Pen (optional)

**5e-1 — Room migration v2 → v3 + annotation model**
52. `AnnotationEntity` + `AnnotationDao` + `AnnotationRepository`. Room migration v2→v3 (CREATE
    TABLE annotations). `@Serializable StrokePoint`, `AnnotationStroke`, `AnnotationPage` models.
    `assembleDebug`.

**5e-2 — Annotation canvas + ViewModel**
53. `AnnotationViewModel` (`@HiltViewModel`): loads annotations for the open comic into a
    `Map<Int, List<AnnotationStroke>>`; exposes `currentPageStrokes`; handles `StartStroke`,
    `AddPoint`, `EndStroke`, `Undo`, `ClearPage`, `Save` events. Persists via
    `AnnotationRepository`. `assembleDebug`.
54. `AnnotationCanvas` composable: transparent overlay with `Modifier.pointerInput(STYLUS)`.
    Draws committed strokes via `Canvas.drawPath`; in-progress stroke draws in real time via
    `drawPath` from the pointer event accumulation. Toggle "annotate mode" from reader chrome
    (pencil icon). `assembleDebug`.

**5e-3 — Hover preview + region-select zoom**
55. Hover preview: in `CoverCard` (library grid) and `PageThumbnailItem` (PageSelector), add
    `Modifier.pointerInput` to detect `PointerType.Stylus` + `isHovered`; show a `Popup` at
    `offset + (16.dp, -100.dp)` with the full cover / page thumbnail at 256 dp width.
56. Region-select zoom: `Modifier.pointerInput` on the page detects a long-press + stylus drag
    (duration > 400 ms, `PointerType.Stylus`, no ink stroke started); draws a `drawRect` selection
    overlay; on `onDragEnd`, calls `zoomableState.animateTo(targetScale, targetOffset)` to fill the
    selected region. Cancelled by second-finger touch. `assembleDebug`.
57. `ktlintCheck` + `test` clean. Annotation ViewModel unit tests (stroke CRUD, undo).

---

## Dependencies

New additions only; all existing catalog entries assumed current.

| Library | Coordinate | Version | Notes |
|---|---|---|---|
| junrar | `com.github.junrar:junrar` | Latest stable (≥ 7.5.5) | RAR4 reading; pure Java, min SDK 34 compatible; verify on Maven Central at implementation time |
| BiometricPrompt | `androidx.biometric:biometric` | Latest stable (≥ 1.2.0-alpha05) | App lock only; check latest stable/RC at implementation time |
| Kotlin Serialization plugin | `org.jetbrains.kotlin.plugin.serialization` | **2.2.10** | Required for metadata editor (matches AGP-bundled Kotlin); add to `[plugins]` + `app/build.gradle.kts` |
| kotlinx-serialization-json | `org.jetbrains.kotlinx:kotlinx-serialization-json` | **1.11.0** | Metadata editor DTOs + annotation stroke JSON |
| Retrofit | `com.squareup.retrofit2:retrofit` | **3.0.0** | Metadata editor MangaDex client |
| Retrofit kotlinx converter | `com.squareup.retrofit2:converter-kotlinx-serialization` | **3.0.0** | Official converter |
| OkHttp logging interceptor | `com.squareup.okhttp3:logging-interceptor` | **4.12.0** | `debugImplementation` only |
| Coil 3 network (OkHttp) | `io.coil-kt.coil3:coil-network-okhttp` | **3.1.0** | MangaDex cover image loading |

**Already present — no change:**
- Commons Compress 1.28.0: SevenZ and TAR reading are built in; no new dependency for CB7/CBT.
- Apache Commons Compress also handles ZIP (already used for CBZ); its `SevenZFile` is the 7z path.
- `androidx.biometric` may already be a transitive dependency of another library — check before
  adding explicitly.
- Room FTS5: built into Android's SQLite everywhere; no extra library.
- `BlurEffect`, `RuntimeShader`, `graphicsLayer`: all Compose Foundation APIs available at
  min SDK 34 — no extra dependency.

**Network permission** (first network feature, required for metadata editor):
```xml
<uses-permission android:name="android.permission.INTERNET"/>
```
Add in Phase 5d-4 alongside the Retrofit/OkHttp addition.

---

## Open questions

1. **RAR5 reading (5a)**: convert-on-import for RAR5 requires being able to *read* RAR5 to
   extract its contents — but we can't read RAR5. The v1 plan is to detect RAR5 and tell the
   user to convert externally. Is this acceptable, or should we investigate bundling a prebuilt
   `libunrar.so` (open-source unrar from rarlab.com, free for non-commercial personal use)?
   A native `.so` would require NDK build setup but would make RAR5 transparent.

2. **Backup format (5c)**: ZIP-of-db-files is fast to implement but brittle across Room schema
   versions (a backup made at v1 can't restore to a v2 schema without a migration path in the
   restore logic). A JSON export (Mihon-style, schema-version-aware) is more portable. For a
   personal single-device app, the db-file ZIP is simpler and lower risk — confirm the approach.

3. **Filter persistence granularity (5b)**: global defaults + per-comic overrides is the plan.
   Should per-series override also be a level (e.g., "all Dorohedoro issues use grayscale")?
   Adds complexity; can be added later. Confirm global + per-comic is sufficient for v1.

4. **App lock timeout (5d)**: the plan re-locks on `ON_STOP` (app goes to background). Should
   there be a configurable grace period (e.g., re-lock after 5 minutes in background, not
   immediately)? Most biometric-lock apps use immediate lock; confirm.

5. **Collections scope (5c)**: should collections be visible in the series list (a series can
   belong to a collection) or only at the comic level? Recommendation: collections contain
   *series*, not individual comics (grouping "Dark Horse Horror" → multiple series). Confirm
   the granularity before building the cross-ref table.

6. **S Pen (5e) as v1 scope**: the product plan explicitly marks S Pen as optional and deferred.
   Confirm whether 5e should target v1 or ship as a 1.x post-ship update. This determines
   whether the v2→v3 Room migration is included before shipping.

---

## Verification

Compile checks after each task; `ktlintCheck` + `test` clean at each sub-milestone boundary.

**Sub-milestone 5a:**
- Unit: `RarComicSource` against a generated RAR4 fixture (natural sort, `ComicInfo.xml`, out-of-
  range, corrupt entry); `SevenZipComicSource` + `TarComicSource` same; `archiveFormatFromMagic`
  discriminates RAR4 / RAR5 / 7z / TAR-by-extension / ZIP. `ConvertComicWorker` result: page
  bytes byte-identical to the originals (no re-encode); output is a valid ZIP; original file
  intact if worker is cancelled mid-run (temp-then-replace pattern).
- Manual: open an actual CBR (RAR4) in the reader → pages render; open a RAR5 file → clear
  "unsupported" error + "convert to CBZ" action offered; open a CB7 and CBT → pages render.

**Sub-milestone 5b:**
- Unit: `PageFilterSpec.toColorFilter()` for grayscale produces luminance-correct matrix (R/G/B
  channels equal the luma formula); sepia adds the correct warm tint; brightness ±1 reaches white/
  black; contrast test; saturation at −1 equals grayscale. `CropBoundsAnalyzer` on a known bitmap.
  `FilterSettingsStore` round-trip (write → read → same spec). ViewModel: `SetFilter` updates
  state + persists.
- Manual: enable grayscale → all pages render in grayscale with no stutter; no cache eviction
  (re-opening the same page without filter change is instant); auto-crop removes white borders on
  a known scanned comic; sharpen increases perceived crispness on a low-DPI scan.

**Sub-milestone 5c:**
- Unit: `Migration(1, 2)` via `MigrationTestHelper` (v1 DB survives upgrade; new tables exist;
  existing rows preserved; FTS5 virtual table queryable). `SeriesDao.findDuplicatePairs()` returns
  expected pairs. FTS5 `MATCH` query returns expected results on a seeded test DB.
- Manual: add two library roots → both appear in the library; scan both → series from both show
  together; remove one root → its series disappear; collections: create "Favourites", add series,
  verify rail appears; series settings: set custom sort name, reopen → series sorted by sort name;
  backup → `.yattabak` file created; restore → app restarts, data is intact.

**Sub-milestone 5d:**
- Unit: `BookmarkRepository` CRUD (Turbine); `LockViewModel` (starts locked when enabled, unlocks
  on `auth success`, re-locks on `ON_STOP`); volume-key dispatch guard (only fires when reader is
  top destination); incognito mode (verify `persistSettings` is not called).
- Manual: bookmark page 12; close and reopen comic → bookmark icon filled on page 12, sheet lists
  it; volume-key paging (with Book Cover Keyboard in DeX): arrows page and volume keys also page;
  app lock: enable, background the app, re-open → lock screen appears; correct biometric → unlocks;
  metadata editor: fetch from MangaDex, confirm match, write back → ComicInfo.xml inside CBZ
  updated; re-scan → series name / credits update; original file intact if write fails mid-way.

**Sub-milestone 5e (optional):**
- Unit: `AnnotationViewModel` stroke CRUD + undo (Turbine/MockK); `StrokePoint` JSON
  serialization round-trip.
- Manual (on Tab S11 with S Pen): draw annotation on a page → stroke appears; close and reopen
  → stroke persists; undo → stroke removed; hover over a cover card → preview popup appears at
  stylus position; region-select drag → telephoto zooms into the selected rectangle, second-finger
  touch cancels the selection.

**Regression bar across all of Phase 5:**
- Phase 3.5 reader: immersive bars, over-pull between volumes, page selector → unchanged.
- Phase 4 adaptivity: spread ⇄ single by window width, list-detail scaffold, keyboard navigation,
  DeX drag-resize → all unchanged.
- CBZ/PDF/folder reading: unaffected by new format dispatch arms.
- `.\gradlew.bat assembleDebug`, `.\gradlew.bat ktlintCheck`, `.\gradlew.bat test` — all green
  before marking Phase 5 complete.
