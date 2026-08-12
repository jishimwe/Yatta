---
type: design
feature: match-review-diff
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/match-review-diff
---

# Match Review Diff — Design

## Overview

The metadata-match review used to ask for confirmation of a batch write-back — up to dozens of
`ComicInfo.xml` rewrites — while showing nothing it would change. All four stages of the plan
shipped: a `ComicDetailLoader` extracted from `ComicSheetViewModel`'s private six-load composition
so the match review can reuse the same Room-tier picture; per-volume lock visibility on the match
grid (Room-only, no file IO); an opt-in per-volume field-by-field diff that renders
`MetadataApplier`'s real output; and a `matched`/`never matched` signal surfaced on both series
surfaces. No schema change — `series.fetched_json`'s existing presence is enough.

## What was built

### Stage 1 — `ComicDetailLoader`

- `domain/comic/ComicDetail.kt` — `ComicDetail` (Room tier: `cwp`, `seriesName`, `lockedFields`,
  `fetchedValues`) and `ComicFileDetail` (file-IO tier: `metadata`, `isConvertible`), plus
  `fetchedFieldValues(SeriesMetadata?)` moved here verbatim from `ui.comic.ComicSheetState`.
- `domain/comic/ComicDetailLoader.kt` — `observe(comicId): Flow<ComicDetail?>` (Room-only,
  re-derives on every `cwp` emission) and `loadFile(comic: Comic): ComicFileDetail` (the explicit
  opt-in archive open + magic-byte convertibility check, consolidated from `ComicSheetViewModel`'s
  private `isConvertibleByMagic`).
- `ComicSheetViewModel` refactored onto the loader with **zero behaviour change**: the
  "already-Loaded → cheap `cwp`-only copy, else full load" guard that stops a later emission from
  clobbering in-progress edits now operates on `ComicDetail` instead of the raw `cwp` flow, but the
  logic is identical.
- `ComicSheetViewModelTest` needed exactly one line touched — its `viewModel()` factory now builds a
  **real** `ComicDetailLoader` from the same mocked `libraryRepository`/`comicSourceFactory` the test
  already stubs, rather than mocking the loader. Every existing `coEvery`/`every` stub and every
  assertion is untouched, which is a stronger proof of "pure refactor" than a mocked loader would
  have been.
- New `ComicDetailLoaderTest` covers the tier split and the failure paths that were six independent,
  untested `runCatching { }.getOrNull()`s inline in the old VM (series-lookup failure, locks-read
  failure, corrupt fetched JSON, archive-open failure, magic-byte detection per format).

### Stage 2 — Locks visible in review (Room only)

- `ComicDao.getLockedFieldsForSeries(seriesId): List<ComicLockedFieldsRow>` — one query for every
  comic's locks under a series, avoiding an N+1 of individual `getLockedFields` calls for a batch
  that can run to dozens of volumes. `LibraryRepository.getLockedFieldsForSeries` parses it to
  `Map<Long, Set<MetadataField>>`.
- `MatchReviewEntry` gains `lockedFields: Set<MetadataField>`, populated once in
  `MetadataMatchViewModel.selectResult`.
- `MatchModeCoverCard` shows a lock glyph on its existing TopStart volume badge when
  `lockedFields.isNotEmpty()` — `CoverBadge`/`CoverCard` gained an additive, backward-compatible
  `icon`/`badgeIcon` parameter (default `null`, every other caller unaffected) rather than a new
  card slot, since the overlay-slot contract's four corners were already spoken for.
- `MetadataMatchUiState.Review.lockedCount` — **included, unskipped** entries with a lock, matching
  `MetadataWriteWorker`'s own gating exactly (a skipped volume is never in the write plan, locked or
  not). `MatchModeBar` shows *"N volumes have locked fields — those values will be kept"* when
  `lockedCount > 0`.
- `MetadataMatchStateTest` locks down that `lockedCount` excludes skipped entries even when they
  carry locks — the case the plan's task 7 specifically asked to verify against the worker's gating.

### Stage 3 — The per-volume diff (opt-in file IO)

- `data/metadata/write/MetadataDiff.kt` — pure `MetadataDiff.project(series, item, existing):
  List<MetadataFieldDiff>`. Calls `MetadataApplier.buildComicMetadata` **twice**: once with
  `item.lockedFields` cleared to get the "what would this become absent any lock" incoming value
  (always shown, even for a locked field — struck through — per the plan's "visibly honoured before
  the write" requirement), and the lock/seriesOnly/current-vs-incoming comparison is done separately
  to classify each field's `DiffFieldStatus`. Projects 8 of `MetadataField`'s 10 cases — `Title` and
  `Publisher` are excluded because `MetadataApplier` never overlays either from a fetch (always
  `existing` verbatim), so a row for them would only ever read "unchanged."
- `DiffFieldStatus` — `Changed`, `Unchanged`, `Locked`, and `NotApplicable` (Volume/IssueNumber under
  `applySeriesOnly`, resolving the plan's open question: these render with an explicit "not included
  — series info only" caption rather than folding into `Unchanged`, so a series-only batch doesn't
  read as if volume data were silently dropped).
- `CoverPrimaryAction.Info` — a third case on the existing sealed `primaryAction` slot (alongside
  `Read`/`Grid`), wired to `MatchModeCoverCard`'s previously-unused BottomEnd corner. Opens the diff
  without colliding with the card's existing tap-to-toggle-skip / long-press-to-remap gestures.
- `MetadataMatchViewModel` gains `ComicDetailLoader`, `openDiff(comicId)`/`closeDiff()`, and
  `Review.openDiff: ComicDiffState?` (`Loading`/`Loaded`). `openDiff` builds the exact same
  `MetadataWriteItem` shape `confirmWriteBack` would send for that entry, so the preview and the
  write can't disagree about which row is which.
- `ui/metadata/MatchDiffSheet.kt` — a `YattaActionSheet` (cover + title + matched-volume supporting
  line) rendering each field as a label + current/incoming pair, struck-through incoming for locked
  fields, a caption for not-applicable ones. Wired into `SeriesDetailGrid` alongside the existing
  `ComicSheet`/match-mode composables.
- `MetadataDiffTest` reuses `MetadataApplierTest`'s exact `series`/`existing`/`matched` fixtures and
  cross-checks every projected value against `MetadataApplier.buildComicMetadata`'s real output.

### Stage 4 — Series fetch state

- `SeriesWithStats` gains `matched: Boolean` (`s.fetched_json IS NOT NULL AS matched`) across all
  four `SeriesDao` stats queries; `Series` domain model gains `matched: Boolean = false`. **No
  migration** — `fetched_json` already exists from `unified-modals`'s `3→4`; this is a derived
  column on existing queries, not a schema change.
- `SeriesInfoDetail` (library grid's `CoverActionsSheet` series header) and `SeriesHeaderText`
  (series-detail hero) both gain a *"Matched to MangaDex"* / *"Never matched"* line.
- `DaoTest.seriesWithStatsMatchedReflectsFetchedJson` (instrumented) confirms `matched` flips the
  moment `fetched_json` is written — not run this session (no emulator), consistent with several
  prior features in this codebase.

## Design decisions

- **No `fetched_at` timestamp — the plan's open question resolved toward "no."** The plan's
  Dependencies section already stated "None," and adding a column purely to print a date would have
  been the one schema change in an otherwise schema-free plan. *"Matched to MangaDex"* /
  *"Never matched"* is what the plan's task 13 actually needs functionally (it gates whether
  reset-to-fetched exists downstream); the date was task 12's nice-to-have. If a date is wanted
  later, it is a small additive follow-up, not a rework of this one.
- **`loadFile` takes a `Comic`, not a `comicId`** (the plan's Tasks section literally wrote
  `loadFile(comicId)`). `ComicSheetViewModel` already has the `Comic` in hand from its own
  `ComicDetail.cwp`, and `MatchReviewEntry.comic` is already a plain `Comic` (not a
  `ComicWithProgress`) — both callers have the exact model the file-IO tier actually needs (`fileUri`,
  `format`), so taking `comicId` would have forced a redundant Room round-trip inside the loader for
  no benefit to either caller.
- **`MetadataApplier.buildComicMetadata`'s real signature** is `(series, item, existing = null)`, not
  the plan's shorthand `(existing, series, volume, locks)` — `volume`/`locks` are carried on
  `MetadataWriteItem`, not separate parameters. `MetadataDiff.project` builds a real
  `MetadataWriteItem` per call rather than reintroducing separate params, so it stays exactly aligned
  with what `confirmWriteBack`/`MetadataWriteWorker` actually construct.
- **A batch `getLockedFieldsForSeries` query, not N `getLockedFields` calls.** The plan's Stage 2
  text didn't specify batch-vs-per-row; per-row would still have satisfied "Room only, no file IO,"
  but would be an N+1 for a series that can run to dozens of volumes — cheap to avoid outright.
- **`ComicDetailLoader.observe` re-derives the Room tier on every `cwp` emission** rather than
  caching it, matching the original inline behaviour exactly: `ComicSheetViewModel` only ever
  consumed the derived fields (`seriesName`/`lockedFields`/`fetchedValues`) on first arrival anyway
  (guarded by its own `is Loaded` check), so recomputing them on a rare later emission and discarding
  the result is wasted work but not a behaviour change — deliberately the smaller diff over a
  cleverer two-method split the plan didn't ask for.
- **`domain/` over `data/` for the loader**, per the plan's own Tasks section (which already named
  the path) rather than its Open Questions section (which re-raised the question). It composes a
  repository and a `ComicSourceFactory` with no storage of its own — a composition, not a source of
  truth.

## Known gaps

- **No on-device verification** — no emulator in the implementing session, consistent with most
  recent features in this codebase. The plan's manual checklist (20+-volume grid opens no archives;
  lock → match → diff → write-back → file still has the locked value end-to-end; unchanged fields
  not reported as changes; never-matched series shows no reset affordance) is unverified.
  `assembleDebug`, the full unit suite, and `ktlintCheck` all pass; the new `DaoTest` case
  (instrumented) was written but not run for the same reason.
- **The diff sheet's loading state reuses `MatchModeBar`'s existing `CircularProgressIndicator`**
  rather than a skeleton. `design-language-plan` §6 and `polish-18-modal-content-plan` (a sibling of
  this plan) already flag that spinner for retirement app-wide; fixing it here would have meant
  either diverging from `MatchModeBar`'s own still-current pattern or partially pre-empting
  `polish-18`'s stage 6, neither of which is this plan's job.
- **`polish-18-modal-content-plan` task 28's open question** ("a `series.match_declined` column …
  defer to `match-review-diff-plan`, which already opens the series table") is **not** addressed
  here — this plan never needed a series-table migration (see the no-timestamp decision above), so
  there was no natural point to also add a decline flag. Still open for whichever plan picks it up.
