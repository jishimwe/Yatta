---
type: plan
feature: polish-02-series-card-cover
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-02-series-card-cover
  - polish-backlog
---

# Polish 02 — Series Cover = First or In-Progress Tome - Plan

> Polish backlog item (§12 → Library & series, 2026-06-30).
>
> **✅ Resolved, as a byproduct of the multiple-library-roots pass (commit `6542844`,
> [[polish-12-multiple-library-roots-design]]), not a dedicated implementation session.**
> `SeriesDao.kt`'s `getSeriesWithStatsById`, `getSeriesWithStatsForLibrary`, and
> `searchSeriesWithStats` queries all project `cover_thumb` as exactly the recommended **Option 1**
> below: a correlated subquery `COALESCE`d ahead of the `cover_comic_id` join —
> `(SELECT ic.cover_thumb_path FROM comics ic JOIN read_progress irp ON irp.comic_hash =
> ic.comic_hash WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0 ORDER BY
> irp.last_read_at DESC LIMIT 1)` falling back to `cover_c.cover_thumb_path`. All three stats queries
> stay consistent, and `cover_comic_id` / `Series.coverThumbPath` are untouched, matching the plan's
> no-migration approach. Code-confirmed; Task 4's DAO instrumented test and Task 5's manual
> read-a-middle-volume check have not been independently re-verified against this specific plan.

## Context

On the home/library grid, a series' displayed cover is fixed to its **first tome** (lowest issue
number), chosen at scan time: `LibraryScanWorker` calls
`libraryRepository.setSeriesCover(seriesId, pairs.firstOrNull().comicId)` (`LibraryScanWorker.kt:151-153`),
which persists `SeriesEntity.cover_comic_id`. `SeriesDao`'s three stats queries then surface that
comic's thumbnail via `LEFT JOIN comics cover_c ON cover_c.id = s.cover_comic_id` →
`cover_c.cover_thumb_path AS cover_thumb`, which flows into `Series.coverThumbPath` and onto every
`CoverCard` / `HeroCarousel` series page.

§12 wants the displayed cover to be the **currently-reading volume's** cover when the series is in
progress, falling back to the first tome otherwise — driven by `ReadProgress`.

The series-**detail** header already does exactly this in the UI via `selectFeaturedComic`
(`SeriesDetailScreenContent.kt:83-89`): the most-recently-read in-progress tome, else the first. This
plan brings the **library grid / hero** series cover in line with that rule.

**Why not just write `cover_comic_id` on progress changes:** progress moves on every page turn, and
the reader's manual "Set as cover" action (`ReaderViewModel.kt:205`) already writes `cover_comic_id`
as an explicit user override. We don't want reading to silently clobber that, nor to issue a DB write
per page. So the in-progress cover should be computed **reactively at query time**, leaving
`cover_comic_id` as the stable, user-settable fallback.

## Scope

**Included:**
- The library grid and the hero's series pages show the in-progress volume's cover when the series
  has an in-progress tome; otherwise the existing `cover_comic_id` (first-tome) cover.

**Excluded:**
- The series-detail header (already correct via `selectFeaturedComic`).
- The reader's manual "Set as cover" override (unchanged — it sets the persisted `cover_comic_id`
  fallback).
- Any new persisted column or Room migration (query-only change).

## Approach

Two ways to make the cover reactive:

1. **Correlated subquery + `COALESCE` in `SeriesDao` (recommended).** Each stats query already
   joins `read_progress` to compute `started_count` / `completed_count`. Add a correlated subquery
   that returns the in-progress volume's `cover_thumb_path` (the series' comic with
   `rp.completed = 0 AND rp.page > 0`, ordered by `rp.last_read_at DESC LIMIT 1`) and
   `COALESCE` it **ahead of** the `cover_comic_id` thumb, reusing the existing `cover_thumb` alias:

   ```sql
   COALESCE(
     (SELECT ic.cover_thumb_path
        FROM comics ic
        JOIN read_progress irp ON irp.comic_hash = ic.comic_hash
       WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0
       ORDER BY irp.last_read_at DESC
       LIMIT 1),
     cover_c.cover_thumb_path
   ) AS cover_thumb
   ```

   Because it aliases to the existing `cover_thumb`, `SeriesWithStats.toDomain()` and the `Series`
   model are **unchanged**, and the cover follows the same reactive `Flow` that already updates
   `started_count` when progress changes.

2. **Selector in `LibraryViewModel`.** Observe per-series in-progress comics and override
   `Series.coverThumbPath` before building `Loaded`. Rejected: needs N extra queries / plumbing and
   duplicates logic the join already has.

**Recommendation:** Option 1 — the `COALESCE` subquery in the three `SeriesDao` stats queries.

## Tasks

1. Update the three `SeriesDao` stats queries — `getSeriesWithStatsById`,
   `getSeriesWithStatsForLibrary`, `searchSeriesWithStats` — to `COALESCE` the in-progress-volume
   cover ahead of the `cover_comic_id` cover in the `cover_thumb` projection. Keep all three
   consistent so the cover is the same on the grid, search results, and (redundantly) detail.
2. Confirm `SeriesWithStats` / `LibraryRepository.toDomain()` need no change (alias unchanged).
3. No Room migration — `cover_comic_id` column and entity untouched.
4. Add/extend a Room DAO instrumented test: a series with an in-progress middle volume reports that
   volume's cover; an unread series reports the first-tome cover; a fully-read series falls back to
   the first-tome cover (no `page>0 AND completed=0` row).
5. `assembleDebug`, then manually verify on a test library: start reading a middle volume of a
   series → the series card on home swaps to that volume's cover; an untouched series keeps its
   first-tome cover.

## Verification

- `assembleDebug` succeeds; `test` passes (existing selector tests unaffected — this is SQL-level).
- Manual: the home grid series cover tracks the in-progress volume and reverts to the first tome
  when no volume is in progress; the reader's explicit "Set as cover" still wins for series with no
  in-progress tome.
