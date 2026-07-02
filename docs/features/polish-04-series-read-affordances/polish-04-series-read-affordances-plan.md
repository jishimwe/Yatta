---
type: plan
feature: polish-04-series-read-affordances
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-04-series-read-affordances
  - polish-backlog
---

# Polish 04 — Series Card Read Affordance + Shared Read-Target Resolver - Plan

> Polish backlog item (§12 → Library & series): "Series card — explicit read affordance". Also
> introduces the shared "which volume to read next" resolver that [[polish-06-recently-added-plan]]
> and the series-detail CTA reuse.

## Context

On the library grid, a series card has exactly one target: tapping it navigates to series detail
(`onSeriesTap` in `LibraryScreenContent.LibraryGrid` → `CoverCard(onClick = { onSeriesTap(series.id) })`).
There is no way to **start/continue reading** from the card — you must open detail and tap the
featured button (`SeriesBottomStrip`, `SeriesDetailScreenContent.kt:342-355`).

§12 wants the series card to carry **two distinct targets**: the body still navigates to detail, and
a separate start/continue-reading button opens the right volume directly.

"The right volume" is the same idea expressed three ways across the app today:
- series detail's `selectFeaturedComic` = most-recent in-progress tome, else first
  (`SeriesDetailScreenContent.kt:83-89`);
- the hero CTA (`HeroCarousel` `HeroCta`) resumes the in-progress tome;
- §12's recently-added rework wants "read the **first unread** volume".

So this plan also factors a single pure resolver, `selectReadTarget`, that all of these can share.

A structural wrinkle: the library grid only has `LibraryUiState.Loaded.series: List<Series>` — it
does **not** carry each series' comic list, so a card can't resolve its target synchronously. The
button must trigger a lazy lookup.

## Scope

**Included:**
- A pure `selectReadTarget(comics): ComicWithProgress?` resolver (generalizes `selectFeaturedComic`).
- A read/continue button on the library series card, distinct from the body's navigate-to-detail tap.
- The lazy resolve-then-open path in `LibraryViewModel` (fetch the series' comics on tap, resolve
  the target, emit an open-comic event the screen turns into reader navigation).

**Excluded:**
- The series-detail page-grid split and "open reader at page N" ([[polish-05-series-page-grid-plan]]).
- The recently-added grouping/See-all ([[polish-06-recently-added-plan]]) — it only **reuses**
  `selectReadTarget`.
- Cover-selection logic ([[polish-02-series-card-cover-plan]]).

## Approach

**Resolver.** Add `selectReadTarget(comics: List<ComicWithProgress>): ComicWithProgress?`:
1. most-recently-read in-progress tome (`progress != null && !completed && page > 0`, max
   `lastReadAt`); else
2. first **unread** tome (no progress, or `page == 0 && !completed`), in the existing
   issue-number sort order; else
3. first tome.
Re-express `selectFeaturedComic` in terms of it (or have it delegate) so there's one rule. Pure +
unit-testable (`LibrarySelectorsTest`).

**Card affordance.** Add an optional `onReadClick: (() -> Unit)? = null` to `CoverCard`; when
present, render a small filled play/resume control over the art (bottom-end, clear of the
[[polish-03-card-badges-plan]] top corners and the bottom progress bar). Body click stays
`onClick` → detail.

**Lazy resolve + navigate.** `LibraryViewModel` gains a one-shot open-comic event stream
(`SharedFlow<ComicWithProgress>` — the VM has none today; navigation currently lives in the
composable). `onSeriesRead(seriesId)` launches a coroutine: `libraryRepository.getComicsForSeries(id)`
`.first()` → `selectReadTarget(...)` → emit. `LibraryScreen` collects the event and calls the
existing nav `onComicTap` (so reader navigation still happens in the composable, per the
architecture rule that ViewModels don't navigate). This keeps the comic list **out** of
`LibraryUiState` and fetched only on demand.

## Tasks

1. Add `selectReadTarget` and re-point `selectFeaturedComic` at it; unit tests in
   `LibrarySelectorsTest` (in-progress wins; else first-unread; else first; empty → null).
2. Add `onReadClick` + the read/continue control to `CoverCard` (designsystem); keep it visually
   distinct from the body tap and clear of badges/progress.
3. `LibraryViewModel`: add an `openComic` one-shot event (`SharedFlow`/`Channel`) and
   `onSeriesRead(seriesId)` that resolves via `getComicsForSeries(...).first()` + `selectReadTarget`.
4. `LibraryScreen`: collect `openComic` and route it to the existing `onComicTap` navigation; thread
   `onSeriesRead` down through `LibraryScreenContent` → `LibraryGrid` → series `CoverCard`.
5. Strings: read/continue content-descriptions (`library_series_read_desc`, etc.).
6. `assembleDebug`, `test`, manual.

## Dependencies

- Shares `selectReadTarget` with [[polish-06-recently-added-plan]]. Whichever lands first adds the
  resolver; the other reuses it.

## Open questions

- Read-control icon style/placement on the card (recommend a small filled play affordance,
  bottom-end). Confirm on device against [[polish-03-card-badges-plan]] corners.

## Verification

- `assembleDebug` succeeds; `test` passes incl. new `selectReadTarget` cases.
- Manual: on a series card, the body opens detail and the read button opens the in-progress volume
  (or first unread / first) directly in the reader; an all-read series opens its first volume.
