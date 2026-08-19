---
type: design
feature: reader-direction-resolution
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-direction-resolution
---

# Reader Direction Resolution — Design

## Overview

Implemented the plan as written: a four-rung precedence chain (`pinned per-comic pick > series.
reading_direction > ComicInfo.xml Manga= > app default`) replaces `ReaderViewModel.open()`'s old
`saved?.direction ?: appDefault`, gated by a new `read_progress.direction_pinned` column (Room
`v5 → v6`, `MIGRATION_5_6`, mirroring `reading_mode_pinned` exactly) so an unpinned persisted
direction can no longer shadow the series/`ComicInfo` chain. No divergences from the plan's
decisions (D1–D6) or implementation steps — the sequence below is what actually shipped.

## What was built

- **`data/local/ReadProgressEntity.kt`**: `directionPinned: Boolean = false` (`direction_pinned`,
  default `0`).
- **`data/local/Migrations.kt`**: `MIGRATION_5_6` (`ALTER TABLE read_progress ADD COLUMN
  direction_pinned INTEGER NOT NULL DEFAULT 0`), KDoc restates the default-`0` rationale.
- **`data/local/YattaDatabase.kt`**: `version = 6`. `app/schemas/…/6.json` regenerated via
  `assembleDebug` and committed.
- **`di/DatabaseModule.kt`**: `MIGRATION_5_6` added to `addMigrations(...)`.
- **`data/ComicSettingsStore.kt`**: `ComicSettings.directionPinned`; `RoomComicSettingsStore`
  reads/writes the new column; `DataStoreComicSettingsStore` reads/writes
  `booleanPreferencesKey("${comicId}_dir_pinned")` as the lazy-migration fallback.
- **`data/LibraryRepository.kt`**:
  - `markComicRead()` now carries `directionPinned = existing?.directionPinned ?: false` forward —
    load-bearing given `ReadProgressDao.upsert`'s `REPLACE` conflict strategy, not cosmetic.
  - New `getSeriesDirection(seriesId): ReadingDirection?`, a one-shot read off the existing
    `SeriesDao.getById`.
- **`ui/reader/ReadingDirectionResolver.kt`** (new): pure `resolveReadingDirection(pinned, series,
  source, appDefault): ResolvedDirection`, plus the `DirectionOrigin` enum
  (`Pinned`/`Series`/`ComicInfo`/`AppDefault`).
- **`ui/reader/ReaderViewModel.kt`**:
  - `open()` hoists one `getComicByUri` lookup (shared with neighbour resolution), reads
    `getSeriesDirection` off it, and resolves direction before publishing `Loaded` — `directionOrigin`
    (new VM-private field) records the winning rung.
  - `currentComicDbId`/`currentSeriesId` now assign synchronously in `open()` off the hoisted
    `Comic`, not inside `resolveNeighbours`.
  - `resolveNeighbours(ComicInput)` → `resolveNeighbours(comic: Comic?)`, reusing the hoisted comic;
    a null comic is a no-op (matching the old silent-miss behaviour) instead of launching a job that
    immediately returns.
  - `loadMetadataSummary(src)` → `loadMetadataSummary(src, comicId)`: applies `ComicInfo.xml`'s
    direction (rung 3) only when `directionOrigin == AppDefault`, and only inside the branch where
    `state.comicKey == comicId` still matches — see the D5 note below.
  - `setDirection()` sets `directionOrigin = Pinned` before persisting.
  - `persistSettings()` / `onCleared()` both write `directionPinned = (directionOrigin == Pinned)`.
- **Tests**: `ReadingDirectionResolverTest` (4, one per rung), 8 new `ReaderViewModelTest` cases,
  2 new/updated `LibraryRepositoryTest` cases, `MigrationTest`'s `migrate5To6_*` pair plus the
  full-chain test extended to `1 → 6`. Two pre-existing `ReaderViewModelTest` cases
  (`open restores saved settings from store`, renamed `open prefers a pinned saved comic direction
  over the app-wide default`) needed `directionPinned = true` added to their fixtures — under the
  old code any saved direction won regardless of pin state, which is exactly the bug being fixed, so
  those assertions were only ever true by the bug's own logic.

## Design decisions confirmed during implementation

- **The `directionOrigin` mutation is gated by the same `comicKey` check as the state copy**, not
  applied unconditionally before it. The plan's D5 names the state-update guard explicitly but
  doesn't call out the origin field; leaving the field mutation outside the guard would let a late
  callback from a comic that's no longer on screen silently flip `directionOrigin` for whatever comic
  *is* now current, potentially blocking a legitimate later `ComicInfo` application for it. Both the
  `state.copy(...)` and the `directionOrigin = ComicInfo` assignment now live inside the single
  `state.comicKey == comicId` branch in `loadMetadataSummary`.

## Verification

- `ktlintFormat` / `ktlintCheck`: clean.
- `assembleDebug`: succeeds; `app/schemas/com.jpishimwe.yatta.data.local.YattaDatabase/6.json`
  regenerated and committed.
- `testDebugUnitTest`: full suite green for everything touched by this change — `ReaderViewModelTest`
  (49, incl. 8 new), `ReadingDirectionResolverTest` (4, new), `LibraryRepositoryTest` (16, incl. 1
  new). One unrelated pre-existing failure elsewhere in the suite
  (`CoverCardOverlayContrastTest`, a Compose screenshot/contrast test in `ui/designsystem`) came from
  concurrent, uncommitted work in another session touching `CoverBadges.kt`/`CoverScrim.kt` — not
  touched by this change and not evidence of a regression here.
- `pixelTabletApi34DebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=…
  MigrationTest` (the plan's `--tests` flag isn't accepted by this managed-device task; the
  `testInstrumentationRunnerArguments.class` property is the equivalent filter): migration coverage
  device-verified on the Gradle Managed Device.

## Known gaps / accepted risk

Per the plan's Risks section, unchanged by implementation. All three are *accepted risks*, not
untracked work — **no issue** for any of them:

- *No issue — accepted (D3).* A comic with no pinned and no series direction can visibly flip `reverseLayout` shortly after open
  once `ComicInfo.xml` resolves (D3, accepted).
- *No issue — spent.* The `v5 → v6` migration reset every comic's direction pin to unpinned — a deliberate one-time
  reset (D2); a user who had manually picked a direction before that build had to re-pick it once,
  after which it pins correctly. Spent: the migration shipped, and Room is at v7.
- A series-level MangaDex-matched direction can override a manual per-comic `ComicInfo.xml` edit made
  in the comic sheet (D1); the reader chrome's direction toggle remains the escape hatch, and
  long-pressing it now writes the app default (#32).
