---
type: plan
feature: library-power
status: superseded
tags:
  - type/plan
  - status/superseded
  - feature/library-power
---

> **Superseded by [[phase5-remainder-plan]]** — see its §1 for the drift audit against this doc.

# Library Power Features: Plan

The library "power user" layer. This was **sub-milestone 5c** of Phase 5 in
`docs/comic-reader-android-plan.md`; it is split out here as an independent feature. It adds multiple
watched roots, user collections, tags, series metadata overrides + per-series settings, full-text
search (FTS5), duplicate detection, and local backup/restore.

Sibling Phase-5 features: [[archive-formats-plan]], [[page-filters-plan]], [[reader-power-plan]],
[[spen-annotation-plan]].

> **Migration ordering.** [[metadata-fetch-plan]] shipped standalone ahead of this feature and took
> `v1 → v2` with only its own `SeriesEntity` columns (`mangadex_id`, `metadata_source`, `summary`,
> `status`). This feature therefore owns `v2 → v3`. Bookmarks live in a separate `v3 → v4` migration
> ([[reader-power-plan]]), and S Pen annotations in `v4 → v5` ([[spen-annotation-plan]]). Version
> numbers are assigned in **ship order** — renumber if these ship out of the assumed order.

---

## Context

### What's already in place (leverage points)

- `ui/library/LibraryViewModel.kt` already observes `getLibraries()` (all roots) but collapses it with
  `firstOrNull()` — multi-root is one ViewModel + UI change away; the Room schema already supports it.
- Room DB is at **v2** (after [[metadata-fetch-plan]]'s `v1 → v2`) with `LibraryEntity`, `SeriesEntity`
  (id, libraryId, name, nameKey, readingDirection, coverComicId, plus metadata-fetch's mangadex_id/
  metadata_source/summary/status), `ComicEntity` (autoincrement `id` PK **and** a stable URI-derived
  `comic_hash`), and `ReadProgressEntity` (keyed by `comicHash`). All additions here build on this via
  an explicit migration — never `fallbackToDestructiveMigration`.
- `ComicSettingsStore` (Preferences DataStore + per-comic key) is the model for `SeriesSettingsStore`.
- `LibraryScanWorker` already runs once per enqueued root; `ScanRepository` can enqueue N workers.
- `<Genre>` / `<Tags>` from `ComicInfo.xml` are already parsed on import — the tag namespace seeds from
  them plus user-created tags.
- **User data keys on `comic_hash`** (matching `ReadProgress`), which is stable across re-scans; Room
  autoincrement `id` is not. New user-data tables follow the hash convention; the FTS index (a derived,
  rebuilt index) uses the integer `id` as its content rowid.

---

## Scope

**Included:**
- **Multiple watched roots** — ✅ **shipped standalone 2026-07-05 as
  [[polish-12-multiple-library-roots-plan]]** (see [[polish-12-multiple-library-roots-design]]; it
  needed no schema change, so it didn't wait on this plan's `v2 → v3` migration). `LibraryViewModel`
  observes all `getLibraries()` flows; `LibraryScreenContent` shows a flat union of series across
  roots; a "Manage libraries" sheet lists roots with a confirmed per-root remove
  (`LibraryRepository.removeLibrary(id)`); re-scan is per-root with an aggregated banner. Treat this
  bullet as done — the rest of this plan's `v2 → v3` scope (collections, tags, series overrides, FTS5,
  duplicate detection, backup/restore) is unaffected.
- **Collections** (user groups of **series** — see Open questions Q3): `CollectionEntity(id, name,
  iconName?, color?)`; `CollectionSeriesCrossRef(collectionId, seriesId)`. CRUD in `LibraryRepository`.
  UI: a "Collections" rail on library home (reuse `CoverRail`); a collection-picker sheet from the
  series context menu; a `CollectionDetailScreen` (series-detail layout variant). Local only.
- **Tags**: `TagEntity(id, name)` (library-wide flat namespace); `ComicTagCrossRef(comicHash, tagId)`.
  Sourced from `ComicInfo.xml` `<Genre>` / `<Tags>` on import **and** user-created. Filter-chip UI on
  the search/filter sheet.
- **Series metadata overrides** (Room columns on `SeriesEntity`): `sort_name`, `custom_color`,
  `custom_cover_uri`, `reading_mode_override`, `fit_mode_override`. Edited via a "Series settings"
  sheet on the series detail screen. `sort_name` is the sort key for title-sorted views;
  `custom_color` overrides the palette-extracted color.
- **Per-series settings** (Phase 4 D2 deferral): `SeriesSettingsStore` (Preferences DataStore, file
  `series_settings`, keyed by `seriesId`) stores reading mode, direction, fit. The reader's load
  cascade (per-comic → per-series → window default) is consumed in [[reader-power-plan]]; this feature
  **builds the store and the Series-settings UI**. See Architecture for the single-source-of-truth note.
- **Full-text search** (FTS5): an `@Fts5` external-content virtual table over `series_name`, `title`,
  `writer`, `penciller`, `summary`. `LibraryDao.searchComics(query)` uses FTS5 `MATCH`; the existing
  `DockedSearchBar` is wired to it instead of the in-memory filter. Built into Android SQLite.
- **Duplicate detection**: flag `(series_name, issue_number)` pairs appearing more than once
  (`SeriesDao.findDuplicatePairs()`, `GROUP BY … HAVING COUNT > 1`). A "Duplicates" filter chip; tapping
  shows both copies with "Remove from library" (does **not** delete the file).
- **Backup/restore**: `BackupRepository` in `data/`.
  - *Backup*: `PRAGMA wal_checkpoint(FULL)`, then ZIP `yatta.db` + the `comic_settings`,
    `filter_settings`, and `series_settings` DataStore files via SAF `ACTION_CREATE_DOCUMENT`. The ZIP
    bundles a JSON manifest with app version + **DB schema version**.
  - *Restore*: SAF `ACTION_OPEN_DOCUMENT` picks a `.yattabak`; **validates the manifest's schema
    version (see below)**; copies the files into app data; restarts the process so Room re-initialises.
  - **Restore schema policy** (resolves Q1): accept a backup whose schema version is **≤** the current
    app's; on first open after restore Room runs its normal migrations to bring it current. **Reject**
    a backup from a *newer* schema with a clear message (we can't migrate backwards). This makes
    restore safe across versions instead of risking a bricked DB.
  - A "Backup & restore" screen in Settings; backup runs inline; restore warns that the app restarts.

**Excluded:**
- **Automatic cloud sync**: local ZIP backup only (Phase 7 adds cloud/OPDS/server sync).
- **Custom collection icons from the filesystem**: predefined emoji/icon set only for v1.
- **Cross-app reading-list import** (e.g. Mihon JSON): out of scope — we own our backup format.

---

## Architecture

### Room schema additions (v2 → v3)

A single explicit `Migration(2, 3)` added to `YattaDatabase.addMigrations(...)`; `YattaDatabase`
bumped to version 3; schema exported (`room.schemaLocation` is already set). Never
`fallbackToDestructiveMigration`. The Room `MigrationTestHelper` must cover this migration.

**`SeriesEntity` additions:**
```sql
ALTER TABLE series ADD COLUMN sort_name TEXT;
ALTER TABLE series ADD COLUMN custom_color INTEGER;
ALTER TABLE series ADD COLUMN custom_cover_uri TEXT;
ALTER TABLE series ADD COLUMN reading_mode_override TEXT;
ALTER TABLE series ADD COLUMN fit_mode_override TEXT;
```

**New tables:**
```sql
CREATE TABLE IF NOT EXISTS collections (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    icon_name TEXT,
    color INTEGER
);

CREATE TABLE IF NOT EXISTS collection_series_xref (
    collection_id INTEGER NOT NULL,
    series_id INTEGER NOT NULL,
    PRIMARY KEY(collection_id, series_id)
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

**FTS5 virtual table (external content):**
```sql
CREATE VIRTUAL TABLE IF NOT EXISTS comics_fts
USING fts5(
    series_name, title, writer, penciller, summary,
    content='comics', content_rowid='id'
);
```

`content_rowid='id'` is the `ComicEntity` autoincrement PK (it exists and is stable for a given scan).
The FTS index does **not** duplicate data and is kept in sync by **rebuilding on every scan completion**
(`INSERT INTO comics_fts(comics_fts) VALUES('rebuild')` at the end of `LibraryScanWorker`). Incremental
triggers can be added later.

### Per-series settings — single source of truth

The original combined plan stored reading mode in **both** `SeriesEntity.reading_mode_override` (Room)
*and* `SeriesSettingsStore` (DataStore), which is two stores to keep in sync. **Decision for v1: the
`SeriesSettingsStore` DataStore entry is the single source of truth for the live per-series reading
preference.** The `SeriesEntity.*_override` columns are **not** a parallel live preference — they exist
only for values that genuinely belong to the *library record* of the series (sort name, custom color,
custom cover) and as the seed shown the first time the Series-settings sheet is opened. The reader's
runtime cascade reads only DataStore (per-comic → per-series → window default), avoiding a Room query
on every page read and avoiding drift. (If a future feature needs the override columns to drive the
reader, reconcile to one store then.)

### Backup/restore restart

Restore copies files into the app data directory then forces a clean Room re-init. `Process.killProcess`
is crude (reads like a crash); prefer closing the Room instance (`db.close()` exposed from
`DatabaseModule` or via a `SessionManager`) and re-launching the start destination where feasible, and
**always** show the "the app will restart" warning before restore.

---

## Tasks

Follows the [[process]] incremental-layer pattern.

**1 — Room migration v2 → v3 + FTS5**
1. Implement `Migration(2, 3)` (SeriesEntity columns + collections/collection_series_xref/tags/
   comic_tag_xref + FTS5 virtual table). Write the `MigrationTestHelper` test. Bump `YattaDatabase` to
   v3. `assembleDebug` + `test`.

**2 — Multiple roots + duplicate detection**
2. ✅ **Shipped** as [[polish-12-multiple-library-roots-plan]] — dropped `firstOrNull()` in
   `LibraryViewModel`; `LibraryUiState` + `LibraryScreenContent` show all roots (flat union);
   "Manage libraries" sheet + `LibraryRepository.removeLibrary(id)`.
3. `SeriesDao.findDuplicatePairs()` (`GROUP BY series_name, issue_number HAVING COUNT > 1`); a
   "Duplicates" filter chip → both copies + "Remove from library" (no file delete). `assembleDebug`.

**3 — Collections + Tags**
4. `CollectionEntity`, `CollectionSeriesCrossRef`, `TagEntity`, `ComicTagCrossRef` entities + `CollectionDao`,
   `TagDao`; `LibraryRepository` collection + tag CRUD.
5. Collections UI (reuse `CoverRail`; "Add to collection" multi-select sheet on series long-press;
   `CollectionDetailScreen`). Tags: filter chips on the search sheet. `assembleDebug`.

**4 — Series overrides + per-series settings**
6. Add the new `SeriesEntity` Kotlin fields; map into the `Series` domain model. `SeriesDetailScreen`
   gains a "Series settings" sheet (sort name, color picker, custom cover SAF picker, reading/fit mode).
   These write the `SeriesEntity` library-record columns via `LibraryRepository`.
7. Implement `SeriesSettingsStore` (DataStore, file `series_settings`, keyed by seriesId). This is the
   single source of truth for the live per-series reading preference; the reader cascade that consumes
   it is built in [[reader-power-plan]]. `assembleDebug`.

**5 — FTS5 search + backup/restore**
8. Wire `LibraryDao.searchComics(query)` to the FTS5 `MATCH` query (JOIN `comics`); rebuild FTS after
   each scan (`INSERT INTO comics_fts(comics_fts) VALUES('rebuild')` at the end of `LibraryScanWorker`);
   point `DockedSearchBar` at it; remove the in-memory search filter.
9. `BackupRepository` (WAL checkpoint + ZIP over SAF, JSON manifest with app + schema version) +
   `BackupSettingsScreen`. Restore: validate manifest, enforce the **≤ current schema** policy
   (reject newer with a message; run migrations on open for older), copy files, restart with the
   "app will restart" warning. `assembleDebug`.
10. `ktlintCheck` + `test` clean; FTS5 query test.

---

## Dependencies

None new. FTS5 is built into Android's SQLite. Backup uses `ZipOutputStream` + SAF (platform). The new
Room columns/tables and the `series_settings` DataStore are the only schema-level additions.

---

## Open questions

1. **Backup format**: ZIP-of-db-files is simple but tied to schema versions. The `≤ current schema`
   restore policy above makes it safe; a JSON export (Mihon-style, fully version-agnostic) is more
   portable but more work. For a personal single-device app, confirm the db-file ZIP + schema policy is
   acceptable for v1.
2. **App lock interaction**: backup/restore writes plaintext DB + DataStore to a user-chosen location —
   note for the [[reader-power-plan]] app-lock/incognito feature that backups are unencrypted.
3. **Collections granularity**: the plan groups **series**, not individual comics (e.g. "Dark Horse
   Horror" → multiple series), hence `collection_series_xref`. Confirm before building the cross-ref.

---

## Verification

`ktlintCheck` + `test` clean at the feature boundary.

- **Unit**: `Migration(2, 3)` via `MigrationTestHelper` (v2 DB upgrades; new tables exist; existing
  rows preserved; FTS5 queryable). `SeriesDao.findDuplicatePairs()` returns expected pairs. FTS5
  `MATCH` returns expected results on a seeded DB. `SeriesSettingsStore` round-trip. Collection CRUD.
- **Manual**: add two roots → both appear; scan both → series from both show; remove one → its series
  disappear; create "Favourites", add a series, rail appears; set a custom sort name, reopen → sorted by
  it; backup → `.yattabak` created; restore → app restarts, data intact; restore a newer-schema backup →
  rejected with a clear message.
- **Regression**: single-root library, series detail, scanning, and palette theming unchanged.
