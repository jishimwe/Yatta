---
type: design
feature: polish-12-multiple-library-roots
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-12-multiple-library-roots
  - polish-backlog
---

# Multiple Library Roots — Design

## Overview

Yatta now supports more than one watched folder. Adding a second root appends it instead of
replacing the first; the library grid, continue-reading, recently-added, and search all show a flat
union across every root; a new "Manage libraries" sheet lists roots with a confirmed per-root
remove; and the three call sites that used to grab "the" library via `getFirstLibrary()` now resolve
the root a comic actually lives under, so write-back/convert/rescan target the right tree even with
two roots present. No Room migration was needed — the schema already modeled many libraries.

## What was built

- `data/local/LibraryDao.kt` — dropped `deleteAll()` and `getFirst()` (both fully dead once their
  only caller moved off them); added `getById(id)`.
- `data/local/SeriesDao.kt` / `data/local/ComicDao.kt` — added library-agnostic union queries
  (`getAllSeriesWithStats`, `searchAllSeriesWithStats`, `getAllRecentlyAddedComics`,
  `getAllInProgressComics`) alongside the existing per-library ones, per the plan's Approach A.
- `data/LibraryRepository.kt` — `addLibraryRoot()` no longer calls `deleteAll()` (still idempotent
  on an existing URI via `getByUri`); new `removeLibrary(id)` (delegates to `deleteById`, FK cascade
  handles series/comics/covers); `getAllSeries()`/`searchAllSeries()`/`getAllContinueReading()`/
  `getAllRecentlyAdded()` wrapping the new DAO queries; `getLibraryById(id)` and
  `getLibraryForSeries(seriesId)` replacing `getFirstLibrary()`.
- `ui/library/LibraryViewModel.kt` — `uiState` observes **all** `getLibraries()` (only short-
  circuits to `Empty` when the list itself is empty, not `firstOrNull()`); `LibraryUiState.Loaded`
  now carries `libraries: List<Library>`; a new top-level `aggregateScanState(states)` combines one
  `ScanState` per root (`running` if any root is scanning, `done`/`total` summed, first non-null
  `error`) via a nested `combine(libraries.map { scanRepository.scanState(it.id) })`; `onStartScan()`
  enqueues a scan per root; new `onRemoveLibrary(id)`.
- `ui/library/RecentlyAddedViewModel.kt` — had the identical single-root `firstOrNull()` bug (not
  called out explicitly in the plan, but the same shape); fixed the same way by switching to the new
  `getAllRecentlyAdded`/`getAllSeries` union queries, which also let the `flatMapLatest` over
  `getLibraries()` be dropped entirely since neither query is scoped to a specific root anymore.
- `ui/library/ManageLibrariesSheet.kt` (new) — a `ModalBottomSheet` listing every root
  (`displayName` + `rootUri`, ellipsized) with a per-row remove `IconButton`; tapping it opens an
  `AlertDialog` (the app's first) confirming the root's Room entry and scanned metadata/covers will
  be removed and that files on disk are never touched; a trailing `SheetAction` row adds another
  root via the same picker the FAB uses.
- `ui/library/LibraryScreenContent.kt` — `TopOverlay` gained a `FolderOpen` icon between search and
  rescan, shown only in the `Loaded` state (nothing to manage when the library is empty) — passed as
  a nullable `onManageLibraries: (() -> Unit)?` so the `Empty`-state call site simply omits it. Opens
  `ManageLibrariesSheet` fed from `uiState.libraries`; the Add FAB is unchanged (still adds directly).
- `data/scan/ConvertComicWorker.kt` — resolves the rescanned root via
  `getComicByUri(uriStr)?.seriesId → getLibraryForSeries(seriesId)` instead of `getFirstLibrary()`;
  the worker only has the comic's own URI in scope, so it reuses the existing `getComicByUri` lookup
  rather than adding a new URI-joining DAO query.
- `data/scan/MetadataWriteWorker.kt` — simpler than the plan anticipated: `MetadataWritePlan` already
  carries `libraryId` directly (a plan is always built for one series' match review, so it can never
  actually span roots), so the fail-fast permission check and the post-write rescan both resolve via
  `getLibraryById(plan.libraryId)` — no per-item root resolution needed.
- `ui/metadata/MetadataEditViewModel.kt` — both call sites (`save()`'s permission check,
  `enqueueRescan()`) resolve via `getLibraryForSeries(state.comic.seriesId)`; `enqueueRescan` gained a
  `seriesId` parameter since it no longer has a `library` closed over from a wider scope.
- `strings.xml` — `manage_libraries_*` entries for the sheet's title, empty state, add/remove
  actions, and the removal confirmation dialog copy (explicitly states files on disk are untouched,
  per the plan's Open Question 4).
- Tests: `LibraryRepositoryTest.kt` gained cases for append-not-replace, URI idempotency,
  `removeLibrary` delegation, and `getLibraryForSeries` resolving the *correct* root across two
  libraries (plus the not-found case). `LibraryViewModelTest.kt` was updated off the old per-library
  stubs (`getSeriesForLibrary`/`searchSeries`/`getContinueReading`/`getRecentlyAdded`) onto the new
  union ones, and gained cases for unioning series across two libraries, aggregate scan state being
  `running` when only one of two roots is scanning, `onStartScan` enqueuing per root, and
  `onRemoveLibrary` delegation. `MetadataEditViewModelTest.kt`'s one `getFirstLibrary()` stub became
  `getLibraryForSeries(10L)` (the fixture comic's `seriesId`).

## Design decisions

- **Kept the per-library DAO/repository queries alongside the new union ones**, per the plan's
  explicit Approach A recommendation — even though after this change nothing in production calls
  `getSeriesForLibrary`/`searchSeries`/`getContinueReading`/`getRecentlyAdded` anymore (both call
  sites that used them moved to the union queries). They're retained as plausible building blocks
  for the deferred per-root-sectioned view (Open Question 2) rather than removed as dead code.
- **`getFirstLibrary()`/`LibraryDao.getFirst()`/`deleteAll()` were deleted outright**, not kept as
  deprecated stubs — the plan explicitly says to prefer removing `getFirstLibrary()` once all
  callers move off it, and nothing else on the codebase used any of the three.
- **No `getLibraryForComic(comicId)` was added.** The plan's Approach section proposed resolving via
  `Comic.seriesId → Series.libraryId → Library`, but every real call site already had either a
  `seriesId` directly in scope (`MetadataEditViewModel`) or an existing path to one
  (`ConvertComicWorker` via `getComicByUri`), or didn't need comic-level resolution at all
  (`MetadataWriteWorker` already had `libraryId` on its plan). Adding a comic-keyed DAO join would
  have been an unused abstraction.
- **`MetadataWriteWorker` needed no per-item/per-root logic**, unlike the plan speculated ("a write
  batch can span roots"). `MetadataWritePlan` is built per series-match-review
  (`MetadataMatchViewModel`), and a series belongs to exactly one library — so a plan's `libraryId`
  is already unambiguous. The plan's general precaution (owning-root resolution) was still followed;
  it just resolves at the plan level instead of needing a distinct-roots-in-batch loop.
- **The "Manage libraries" icon only appears once a library exists.** `TopOverlay`'s new icon param
  is a nullable lambda; the `Empty`-state call site passes `null` so the icon never renders when
  there's nothing to manage, rather than showing a sheet that can only ever say "no libraries yet."
- **Removing the last root falls straight through to the `Empty` state**, closing the sheet along
  with it — no special-cased "sheet stays open on an empty list" handling, matching the plan's
  manual-verification expectation ("remove the last root → Empty state").
- **`AlertDialog` is new to the codebase** (the removal confirmation) — every other confirming
  interaction so far has been a `ModalBottomSheet` row; a per-root destructive action warranted a
  modal dialog instead of a dismissible sheet row a user could tap through by habit.

## Known gaps

- **On-device verification — done 2026-07-18.** Closed. The implementing session had no device
  (`adb devices` / `emulator -list-avds` both empty), but the multi-root row is explicitly ticked off
  in [[project-state-2026-07-18]]'s scorecard and Addendum 2, and the 2026-08-10 device pass then
  re-confirmed the live surface on v1.0.6: per-root stats correct against a real two-root library
  (376 comics · 13 series + 257 · 7 = 633/20), per-root Rescan/Remove present, healthy state with no
  false `GrantMissing`. That pass also turned up the one real defect this feature had — both roots
  rendering as "Books" (#19, since fixed).
- **Flat union only, no per-root sections** — *no issue: deliberately deferred* (the plan's Open
  Question 2). A series from root A and one from root B render as indistinguishable grid cells.
- **No duplicate collapsing across roots** — *no issue: explicitly excluded*, and owned by
  [[library-power-plan]]'s duplicate-detection feature as re-baselined in [[phase5-remainder-plan]].
