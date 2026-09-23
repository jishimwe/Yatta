---
type: plan
feature: file-cap-refactor
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/file-cap-refactor
---

# File-Cap Refactor — Plan

Resolves #69 (20 main-source files over the 300-line cap, the worst still growing) the way the
issue asks: **decide, then make the decision true.** The decision is a *targeted* refactor, not a
reorganisation — the package layout, layering and deferred module split are sound (see §2). Only
the files that are both oversized **and** on the path of the next two feature units are split.

Every task is **behaviour-preserving**. No UI change, no schema change, no golden re-record. The
existing unit tests and goldens are the safety net; a task that needs a test *changed* (rather than
an import fixed) has changed behaviour and is wrong.

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] A1 · Move `ComicInfoParser` out of `data/scan/` so `reader/source/` stops depending on `data/`
- [x] A2 · Move `LibraryRepository`'s `toDomain()` mappers into `data/LibraryMappers.kt`
- [x] A3 · Split `LoadedReader` out of `ReaderScreenContent.kt` into cohesive files, each under the cap
- [x] A4 · Extract `ReaderViewModel`'s neighbour/volume-switch and settings-persistence logic into plain collaborators
- [x] A5 · Split `SettingsSheetContent.kt` under the cap
- [x] B1 · Extract `LibraryScanWorker`'s tree walk and metadata collection into a plain, testable class
- [x] B2 · Amend `style-guide.md`: the cap as a guideline with named exemptions (after the splits land)

## 1. Why now, and why these files

Ranked by size × churn (commits touching the file since 2026-07-23):

| File | Lines | Churn | Next feature that touches it |
|---|---|---|---|
| `ui/reader/ReaderScreenContent.kt` | 686 | 17 | every reader change |
| `ui/reader/ReaderViewModel.kt` | 759 | 15 | [[comic-identity-plan]] (progress key) |
| `ui/settings/SettingsSheetContent.kt` | 321 | 18 | settings Pass 3 (#32–#38) |
| `data/LibraryRepository.kt` | 552 | 6 | 5c-A Search |
| `data/scan/LibraryScanWorker.kt` | 494 | 6 | [[comic-identity-plan]] (`content_key` from the page manifest) |

Splitting after those features land means untangling new logic as well as old. **Part A lands
before 5c-A Search; Part B lands before comic-identity.**

## 2. Explicitly out of scope

- **Multi-module split** — still deferred; nothing at ~36k LOC shows build-time or coupling pain.
- **Sub-packaging `ui/designsystem/`** (62 flat files) — prefix-grouped already; high import churn,
  no gain. #108's problems are visual hierarchy, not code structure.
- **Growing `domain/` into a use-case layer** — ceremony without a driver.
- **Cohesive oversized files** — `AnchoredGlassSheet` (own plan, [[anchored-modals-plan]]),
  `SinglePager`, `BoundaryOverpull`, `PageTrackerTrack`, `PageTracker`, `ReaderPage`, `GlassSheet`,
  `FloatingGlass`, `CoverCard`. Gesture/physics/layout code reads better whole; B2 names them as
  exemptions instead.

## 3. How

### A1 — `ComicInfoParser`
All five archive sources in `reader/source/` import `data.scan.ComicInfoParser`: the reader engine
(future `:core:reader-engine`) depends on the data layer. Move it to `reader/` (it parses a file
*inside* a comic — reader-engine territory). Update imports in main and test sources; move its test
alongside if one exists.

### A2 — `LibraryRepository` mappers
Lines ~428–552 are `private` `toDomain()` extensions. Move them to `data/LibraryMappers.kt` as
`internal` extensions. No signature changes on the repository.

### A3 — `LoadedReader`
`LoadedReader` is one ~455-line composable. Split along its existing seams, keeping state
ownership where it is (hoisted state stays in `LoadedReader`, passed down):
- **`ReaderEffects.kt`** — the chrome auto-hide `LaunchedEffect`, the window-driven spread⇄single
  resolver, the grid-reveal effect, `BackHandler`/`PredictiveBackHandler` wiring — as one or more
  `@Composable` functions taking explicit parameters.
- **`ReaderModalLayer.kt`** — the page-actions sheet, comic sheet, report-problem sheet,
  volume-switch prompt and direction-default prompt block.
- `LoadedReader` itself (pager host + chrome) moves to **`LoadedReader.kt`** if
  `ReaderScreenContent.kt` is still over the cap.

The long rationale comments are load-bearing history — **move them with their code, verbatim.**
Previews stay in `ReaderScreenContent.kt` so golden names don't change.

### A4 — `ReaderViewModel`
Keep the `@Inject` constructor **unchanged** so `ReaderViewModelTest` and DI need no edits. Extract
plain (non-injected) classes constructed inside the VM:
- **`VolumeNavigator`** — `prevInput`/`nextInput`/`nextSavedPage`, `resolveNeighbours`,
  `openAdjacent`'s resolution half, `resolveVolumeSwitch`. Takes `libraryRepository` and
  `volumeAvailability`.
- **`ReaderSettingsPersister`** — `persistSettings`, the debounced `pendingFilterSave` pipeline,
  `saveFilterAsDefault`, `promoteDirectionToDefault`. Takes the three settings stores and a scope.

The VM stays the only writer of `_uiState`. Target: VM under ~450 lines (below the cap is not
required for the VM; the goal is one responsibility per class). Collaborators under 300.

### A5 — `SettingsSheetContent`
Only just over; extract a section or the row-builder helpers to a sibling file, following the
existing `Settings*Section.kt` pattern.

### B1 — `LibraryScanWorker`
Move `walkTree` (and its `Child`), `collectMetadata`, `isArchiveFilename`, `resolveFormat`,
`formatOf` and `ComicCandidate` into **`data/scan/LibraryTreeWalker.kt`** — a plain class with an
`@Inject` constructor taking what it needs. The worker keeps `doWork` orchestration and injects the
walker. This is the seam #82 (no SAF walk test coverage) needs; B1 does **not** add those tests.

### B2 — style guide
Only after A1–B1 land. Rephrase `style-guide.md:46` as a guideline, list the §2 exemptions by name
with a one-line reason each, and keep `:265`'s god-class warning. Closes #69.

## 4. Verification per task

`ktlintFormat`, then `ktlintCheck assembleDebug testDebugUnitTest lintDebug
compileDebugAndroidTestKotlin` (the full local gate; `verifyRoborazzi` is CI-only on Windows).
One commit per task, scope `reader` / `library` / `scan` / `settings`, type `refactor`, with the
task board box checked in that same commit.

## 5. Outcome

Landed `5b82143`…`a5efc5b` (A1–B1) plus B2. Over-cap main-source files went from 20 to 17: nine are
named exemptions, eight remain as debt tracked in #69. **A4 missed its size target:**
`ReaderViewModel` is 713 lines, not ~450. The responsibility split landed, but what's left is
mostly `open()` (~110 lines) and KDoc. The next cut is `open()` and `errorMessageFor`.
Deviations from §3: `VolumeNavigator` doesn't take `volumeAvailability` (it's unused in that
scope); `ReaderSettingsPersister` takes a `currentComicId` lambda so the debounced save reads the
live comic; `ReaderPagerSurface.kt` and `LibraryCandidateFormat.kt` were added so that no new file
lands over the cap.
