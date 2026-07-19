---
type: plan
feature: match-review-diff
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/match-review-diff
---

# Match Review Diff — Plan

> **Status:** implemented — see [[match-review-diff-design]] for what was actually built (all four
> stages landed in one pass) and its known gaps (no on-device verification; the no-timestamp decision
> on the plan's own open question).
>
> One of three plans from the post-implementation content review of [[unified-modals-design]].
> Siblings: [[polish-18-modal-content-plan]] (contents) and [[anchored-modals-plan]] (shell geometry).
> This plan is the **data** half: extract the comic-detail composition the comic sheet owns privately,
> and spend it on the surface that needs it most — the match review, which currently asks for
> confirmation of a 27-file write-back while showing nothing it will change.
> Review artifact: https://claude.ai/code/artifact/3b154840-f1ce-450f-abbc-1f9dcd5b69e2

## Context

`ComicSheetViewModel.loadDetails` composes six loads for one comic. They fall into two very different
cost tiers, and that line governs what any other surface can reuse:

| Load | Source | Cost |
|---|---|---|
| `cwp` | `getComicWithProgressById` — comic row + progress | Room *(subscribed)* |
| `seriesName` | `getSeriesById` | Room |
| `metadata` | `ComicSourceFactory.open(…).metadata()` — the archive's `ComicInfo.xml` | **File IO** |
| `isConvertible` | `contentResolver` → first 8 magic bytes | **File IO** |
| `lockedFields` | `comics.locked_fields` | Room |
| `fetchedValues` | `series.fetched_json` → `SeriesMetadata` → per-field map | Room |

The metadata-match flow has the deepest overlap with this dataset in the app, and it runs in **both**
directions. The flow *produces* `series.fetched_json` (`MetadataWriteWorker.reconcileSeriesMetadata`).
Its write-back is *gated by* `comics.locked_fields`, re-read from Room per item at write time. And it
*overwrites* the archive's `ComicInfo.xml` wholesale, protected only by the overlay-preserve rule.

It displays none of them. `MetadataMatchUiState.Search` carries `query`, `results`, `isSearching`,
`error` — nothing local at all. `Review` does slightly better with `MatchReviewEntry(comic, entry)`,
but that is the Room row only: no current field values, no lock set. **The user confirms a write-back
across every volume in a series without being shown a single value it will change, or any evidence
that the fields they locked will be honoured.**

The fix is unusually cheap for its weight, because the preview logic already exists and is already
pure: `MetadataApplier.buildComicMetadata(existing, series, volume, locks)` computes exactly the
outcome a diff would show, and is unit-tested ([[unified-modals-design]] stage 3). The review UI can
render its output directly — no new write logic, and no second source of truth about what a fetch does.

## Scope

**Included:**

- A `ComicDetail` loader extracted from `ComicSheetViewModel`, with the two cost tiers separated so the
  expensive one is an explicit opt-in.
- `ComicSheetViewModel` refactored onto it — same behaviour, no UI change.
- The match review as a **diff**: current → incoming, per field, with locked fields shown as excluded.
- Lazy per-comic loading of `ComicInfo.xml` so the grid never opens N archives.
- The series-scoped fetch state (*matched on «date»* / *never matched*) surfaced where it belongs.

**Excluded:**

- **The match sheet's own content fixes** — skeleton, search-on-open, content sizing, identity header,
  the "no match" exit — are [[polish-18-modal-content-plan]] stage 6. This plan touches the **Review**
  surface (match mode on the grid); that plan touches the **Search** sheet. They are separable and can
  land in either order.
- **`PageActionsSheet`'s identity header.** It reads the same *kind* of data but needs no loader:
  `ReaderUiState.Loaded` already carries `comicId` and `seriesVolumeLabel`. It stays in
  [[polish-18-modal-content-plan]] task 11 precisely because it costs nothing.
- **Bulk "lock across series"** — still the follow-up [[unified-modals-plan]] §9 records.
- **Per-comic Volume/Count in the reset scope.** Out of scope for v1 there, and unchanged here.

## Approach

**Separate the tiers at the type level, not by convention.** The loader returns the Room tier eagerly
and exposes the file-IO tier behind an explicit call. A caller has to *ask* for an archive open rather
than receiving one by default. That boundary is the thing that keeps a review grid from accidentally
opening twenty-seven archives — a comment saying "don't do this in a list" would not.

**Extract only because there are three consumers.** `loadDetails` composing six loads privately was
correct when one sheet needed it. With the match review reading the same picture, the second copy of
"how you assemble a comic's detail" would drift — particularly the `toLockedFields()` parse and the
`fetched_json` deserialise, which both have a silent-null failure path (`runCatching { … }.getOrNull()`)
today. Two copies of a silent failure path is how a lock quietly stops being honoured.

**Render the applier's output, don't re-derive it.** The diff shows
`buildComicMetadata(existing, series, volume, locks)` against `existing`. If the applier's behaviour
changes, the preview changes with it, by construction.

**Lock evidence is the cheap half and the important half.** Locked fields come from Room, so the grid
can show *which fields this volume will refuse* without touching a file. The full field-by-field diff —
which needs `ComicInfo.xml` — loads only for a row the user opens.

## Tasks

### Stage 1 — Extract the loader *(no UI change)*

1. `domain/comic/ComicDetail.kt` — the Room-tier result (`cwp`, `seriesName`, `lockedFields`,
   `fetchedValues`) plus `ComicFileDetail` (`metadata`, `isConvertible`) as the opt-in tier.
2. `domain/comic/ComicDetailLoader.kt` — `observe(comicId): Flow<ComicDetail>` for the Room tier,
   `loadFile(comicId): ComicFileDetail` for the expensive one. Failure policy becomes explicit and
   shared instead of six independent `runCatching`s.
3. Refactor `ComicSheetViewModel` onto it. **Behaviour must not change** — `getComicWithProgressById`
   stays subscribed for the sheet's lifetime while the rest stay one-shot, which is what stops a later
   `cwp`-only emission from clobbering in-progress edits (see that VM's doc comment).
4. `ComicSheetViewModelTest` stays green unmodified; add `ComicDetailLoaderTest` for the tier split and
   the failure paths that were previously silent.

### Stage 2 — Locks visible in review *(Room only, no file IO)*

5. `MatchReviewEntry` gains `lockedFields: Set<MetadataField>`, populated from Room when the review is
   built.
6. `MatchModeCoverCard` marks a volume that has locked fields, and `MatchModeBar` summarises the batch:
   *3 volumes have locked fields — those values will be kept.*
7. Unit-test that the summary counts match the write-back's own gating — the same `lockedFields` the
   worker re-reads per item.

### Stage 3 — The per-volume diff *(opt-in file IO)*

8. Opening a volume in match mode loads that comic's `ComicFileDetail` and shows a field-by-field
   diff: current → incoming, computed by calling `MetadataApplier.buildComicMetadata` with the same
   arguments the worker will use.
9. Locked fields render as excluded — the incoming value struck through, the current value retained —
   so the lock is visibly honoured *before* the write rather than discovered afterwards.
10. Fields where incoming equals current render as unchanged rather than as a change, so the diff
    reports the real size of the edit.
11. Unit-test the diff projection against `MetadataApplierTest`'s existing cases so the two cannot
    disagree.

### Stage 4 — Series fetch state

12. Surface *matched to MangaDex on «date»* / *never matched* on the series surfaces
    (`CoverActionsSheet`'s series header, series detail). `series.fetched_json` already carries this;
    the comic sheet reads it per-comic to derive per-field values, but the fact it encodes is
    series-scoped.
13. This is also the state that determines whether reset-to-fetched exists downstream — currently the
    user can only discover that by opening a volume and looking for a ↺ that may never appear.

## Dependencies

None. Every query, worker, and applier this plan builds on already exists; `MetadataField` already
lives in `model/` (moved there in [[unified-modals-design]] stage 3 precisely so both layers could
share it).

## Open questions

- **Does `fetched_json` need a timestamp?** Task 12 wants *matched on «date»*, and the column stores
  only the serialised `SeriesMetadata`. Either add `series.fetched_at` (a schema change this plan
  otherwise avoids), or show the state without a date.
- **Diff granularity for `seriesOnly` batches.** When `SetSeriesOnlyForAll` is on, volume-derived
  fields do not apply, so the diff is series-fields-only. Confirm that reads clearly rather than
  looking like the volume fields were silently dropped.
- **Should the loader live in `domain/` or `data/`?** [[architecture]] puts use-cases in `domain/`, but
  this one composes a repository and a `ComicSourceFactory`, which is closer to a repository's job.
  `domain/` is proposed on the grounds that it is a composition with no storage of its own.

## Verification

- `assembleDebug`, `test`, `ktlintCheck` pass after each stage.
- Stage 1 is a pure refactor: `ComicSheetViewModelTest` must pass **unmodified**. If it needs editing,
  behaviour changed and the stage is wrong.
- New tests: `ComicDetailLoaderTest` (tier split, failure paths); lock-summary counts; the diff
  projection cross-checked against `MetadataApplierTest`.
- **Manual, on the tablet:**
  - Match a series with 20+ volumes: the grid loads with **no** archive opens (watch for jank; confirm
    with a log or a trace that `ComicSourceFactory.open` is not called per row).
  - Lock `Writer` on one volume, run a match: that volume is marked in the grid, the batch summary
    counts it, its diff shows Writer excluded, and after the write-back the file still has the locked
    value — the end-to-end assertion that all three layers agree.
  - Open a volume's diff and confirm unchanged fields are not reported as changes.
  - A never-matched series shows *never matched* and offers no reset affordance in the comic sheet —
    the two halves of task 13 agreeing.
