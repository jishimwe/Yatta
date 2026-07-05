---
type: plan
feature: polish-12-multiple-library-roots
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-12-multiple-library-roots
  - polish-backlog
---

# Multiple Library Roots — Plan

> ✅ **Shipped 2026-07-05** — see [[polish-12-multiple-library-roots-design]] for what was actually
> built (a few details differ from this plan: no `getLibraryForComic`, `MetadataWriteWorker` resolves
> via `plan.libraryId` directly rather than per-item, and `RecentlyAddedViewModel` was fixed for the
> same `firstOrNull()` bug even though this plan didn't call it out by name). On-device manual
> verification from this plan's Verification section was **not** run — no emulator/device was
> available in the implementing session.

> Polish backlog (§12 → Library & series): "Multiple library roots — Yatta is single-root only today …
> picking a second folder replaces the first instead of adding to it. Already scoped as Phase 5c in
> [[library-power-plan]] … flagged here too since it hasn't shipped." *(2026-07-01)*

## Context

This is the **"Multiple watched roots"** slice of [[library-power-plan]], **carved out to ship
standalone**. It is the natural first slice of that plan because — unlike collections, tags, FTS, and
backup — it needs **no Room migration**. The schema already models many libraries; the app just
collapses them to one at two points. Shipping it independently (like [[metadata-fetch-plan]] and
[[archive-formats-plan]] were split out of Phase 5) gets multi-root value out ahead of the larger
library-power work and avoids entangling it with that plan's `v2 → v3` migration.

### Why it's single-root today (the two collapse points)

1. **`data/LibraryRepository.addLibraryRoot()`** — deliberately Phase-2 single-root: it calls
   `libraryDao.deleteAll()` (cascade-deleting the previous root's series/comics) before inserting the
   new `LibraryEntity`. So adding a second folder **replaces** the first.
2. **`ui/library/LibraryViewModel`** — `getLibraries().flatMapLatest { libraries ->
   libraries.firstOrNull() ?: Empty; … combine(seriesForLibrary(lib.id), scanState(lib.id),
   continueReading(lib.id), recentlyAdded(lib.id)) }`. Everything downstream is keyed to a single
   `lib.id`, and `LibraryUiState.Loaded` holds a singular `library: Library`.

### What already supports multi-root (leverage points)

- **Schema:** `LibraryEntity` is a normal table (`libraryDao.getAll()` returns all, ordered by
  `added_at`); `SeriesEntity.libraryId` FK's to it; FK cascade already deletes a library's series/comics
  (relied on by `deleteAll()` today). **No migration needed.**
- **Removal:** `LibraryDao.deleteById(id)` already exists (currently unused) and cascades.
- **Scanning:** `ScanRepository.startScan(libraryId, rootUri)` enqueues a **unique-per-library**
  `LibraryScanWorker` (`"library_scan_$libraryId"`), and `scanState(libraryId)` is a per-library flow.
  Multi-root scanning is just enqueueing/observing N of them.
- **SAF add flow:** the `onAddLibraryRoot` FAB + composable-side SAF picker already exist; only the
  repository behaviour behind it changes.

## Scope

**Included:**
- **Stop replacing.** `addLibraryRoot()` drops `deleteAll()`; adding a folder **appends** a root
  (still idempotent on the same URI via `getByUri`).
- **Union the library.** `LibraryViewModel` observes **all** roots (drop `firstOrNull()`) and presents
  a flat union of series across roots, plus unified continue-reading, recently-added, and an aggregated
  scan state. `LibraryUiState.Loaded` carries `libraries: List<Library>` (+ the unioned lists).
- **Remove a root.** `LibraryRepository.removeLibrary(id)` → `libraryDao.deleteById(id)` (FK cascade
  removes its series/comics/covers). A lightweight **"Manage libraries"** sheet lists roots with a
  per-root remove (confirmation), reachable from the top cluster.
- **Re-scan all.** The rescan affordance enqueues a scan per root; the banner reflects aggregate
  progress.
- Empty state when **zero** roots (not "zero after firstOrNull").
- **Point write-back / convert at the right root.** Three existing call sites resolve "the" library via
  `getFirstLibrary()` and are correct *only while there is one root*: `ConvertComicWorker` (rescan after
  repack-to-CBZ), `MetadataWriteWorker` (fail-fast write-permission check), and `MetadataEditViewModel`
  (manual-edit write path). The moment a second root exists each can target the wrong tree — the
  converted file's own root is never rescanned, or the wrong root's write permission is checked
  (false-pass → the "write-back failed forever" symptom that check exists to prevent). Rewire all three
  to resolve the **owning** library from the comic (`Comic.seriesId → Series.libraryId →
  Library.rootUri`). These are not pre-existing bugs — this feature introduces them by allowing a
  second root, so they ship *with* it, not after.

**Excluded (stay in [[library-power-plan]]):**
- Collections, tags, series overrides/per-series settings, FTS5 search, duplicate detection,
  backup/restore. (This plan touches none of the `v2 → v3` schema.)
- **Per-root grouping / sectioned UI.** v1 is a **flat union** (matches the library-power plan's
  "simplest v1"); a roots-as-sections library view is a later refinement.
- **Duplicate collapsing across roots.** Same series under two roots shows as two rows (different
  `libraryId`); dedup is library-power's duplicate-detection feature.

## Approach

### Repository
- `addLibraryRoot(rootUri, displayName)`: keep the `getByUri` idempotency guard; **remove
  `deleteAll()`**; insert and return the id. (One-line-ish change; update the stale Phase-2 comment.)
- `removeLibrary(id)`: `libraryDao.deleteById(id)` (cascade handles the rest).
- **Union queries.** Continue-reading and recently-added are conceptually *global*, but today's DAO
  queries filter by `libraryId`. Two viable shapes:
  - **A (recommended): library-agnostic DAO queries** — add `getInProgressComicsAll(limit)` /
    `getRecentlyAddedComicsAll(limit)` (and an all-libraries series query) with **no `libraryId`
    filter**, keeping the existing per-library ones for any per-library callers. One query, no dynamic
    flow-combining.
  - **B: combine per-library flows** in the repo/VM (`combine(libraries.map { … })`). More moving
    parts for a dynamic N; avoid unless a per-library breakdown is needed.
  Recommend **A** for the global lists; series can also use an all-libraries query returning the union
  already sorted by `name_key`.
- Search: an all-libraries `searchSeries(query)` variant (drop the `libraryId` filter), or union per
  root.

### ViewModel
`getLibraries().flatMapLatest { libraries -> if (libraries.isEmpty()) Empty else combine(
unionSeries(query), aggregateScanState(libraries), continueReadingAll(), recentlyAddedAll()) { … Loaded(
libraries = libraries, …) } }`.
- **Aggregate scan state:** `combine(libraries.map { scanRepository.scanState(it.id) }) { states ->
  … }` → running if any running; sum done/total; first error. This is the one place a dynamic combine
  is justified (scan state is inherently per-worker).
- `onStartScan()` enqueues `startScan(id, rootUri)` for **every** root.
- `onRemoveLibrary(id)` → `viewModelScope { libraryRepository.removeLibrary(id) }`.

### Write-back & convert (owning-root resolution)
`getFirstLibrary()` is a single-root shortcut that silently misfires once a second root exists. Add a
DAO query that resolves a comic's owning library — e.g. `getLibraryForComic(comicId)` /
`getLibraryForSeries(seriesId)` joining `comics → series → libraries` and returning the
`LibraryEntity` (id + `rootUri`) — and replace the three `getFirstLibrary()` call sites with it:
- **`ConvertComicWorker`** — after repack, rescan the *converted comic's* root, not the first-added one.
- **`MetadataWriteWorker`** — run the fail-fast write-permission check against the root each item
  actually lives under. A write batch can span roots, so check per **owning root** (the distinct roots
  in the batch), not one global root.
- **`MetadataEditViewModel`** — resolve the edited comic's own root for its write path.
Keep `getFirstLibrary()` only where "any library" is genuinely acceptable; prefer removing it once
these callers move off it.

### UI
- `LibraryUiState.Loaded.library: Library` → `libraries: List<Library>`; update
  `LibraryScreenContent` and its previews/fakes.
- Add a **"Manage libraries"** `ModalBottomSheet`: rows of root `displayName` + path with a remove
  button + confirm. Entry point: a new item in the top cluster (`TopOverlay`) — e.g. a small
  "libraries" icon next to Add — keeping the pinned-cluster idiom. (When the Settings screen lands it
  can host this too; for now the sheet is self-contained.)
- The Add FAB is unchanged; the grid now shows the union.

## Open questions

1. **Where does "Manage / remove root" live?** A sheet from the top cluster now, or wait for the
   not-yet-built Settings screen? Recommend the **sheet now** (self-contained, no dependency on
   Settings) and let Settings re-surface it later. Aligns with [[polish-11-cover-long-press-actions-plan]]'s sheet
   idiom.
2. **Union vs. sectioned-by-root view.** v1 is a flat union (recommended, matches library-power). Do
   we want per-root section headers even in v1? (Deferring keeps the grid simple.)
3. **Global DAO queries vs. combining flows** (Approach A vs. B). Recommend A (agnostic queries) for
   continue-reading/recently-added/series; B only for scan state. Confirm before adding DAO methods.
4. **Remove-root confirmation copy** — make clear it removes the library entry and its scanned
   metadata/covers but **never deletes the user's files** (the product promise).

## Dependencies

None new. Pure ViewModel + repository + DAO-query + UI change; **no Room migration** (the schema
already models multiple libraries). Coordinate only insofar as [[library-power-plan]] should mark
"Multiple watched roots" as shipped here and keep its `v2 → v3` migration for the rest.

## Verification

- `assembleDebug` succeeds after each layer; `test` passes; `ktlintCheck` clean.
- **Unit (repo/VM):** `addLibraryRoot` no longer deletes existing roots (add A then B → both persist);
  `removeLibrary` removes only the targeted root's series (cascade); the VM unions series from two
  libraries; aggregate scan state is "running" when any root scans. Turbine on `uiState`.
  `getLibraryForComic`/`getLibraryForSeries` returns a comic's **own** library across two roots (not
  always the first-added one).
- **Manual:** add root A, scan → its series appear; add root B, scan → **both** roots' series appear
  (A not replaced); rescan → both roots re-scan, banner shows aggregate progress; remove root A → only
  A's series disappear, B intact, **files on disk untouched**; remove the last root → Empty state.
- **Write-back / convert across roots:** with roots A and B both present, run a metadata write-back and
  a convert-to-CBZ on a comic under root **B** → **B** is the root rescanned and the permission check
  targets **B** (not A); repeat under A.
- **Regression:** single-root behaviour (one root: grid, hero, continue-reading, recently-added,
  search, series detail, **plus convert + write-back**) unchanged.
