---
type: plan
feature: polish-06-recently-added
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-06-recently-added
  - polish-backlog
---

# Polish 06 — Recently-Added: Group by Series, See-All, Panel - Plan

> Polish backlog items (§12 → Library & series): "Recently added rail" and "Recently added — group
> by series + read-next" (2026-06-30, which supersedes the earlier per-volume rail item).

## Context

Today the recently-added section is a bare `CoverRail` of **individual volumes**
(`LibraryScreenContent.LibraryGrid`, lines 355-363): `items = uiState.recentlyAdded`
(`ComicWithProgress`, from `getRecentlyAddedComics` ordered by `added_at DESC LIMIT 20`), titled by
`library_section_recently_added`, and shown only when the hero isn't already the `RecentlyAdded`
kind. Tapping a cover opens that volume in the reader.

§12 asks for three changes:
- **Group by series**, not individual volumes — show one cover per series.
- **Tapping a cover opens series detail** (not the reader).
- The section gets a **"See all"** affordance and lives in a proper **panel/container**, not a bare
  rail.
- (Cross-cutting) the series surface gains a button to **read the first unread volume** — this is
  the `selectReadTarget` resolver from [[polish-04-series-read-affordances-plan]] applied to the
  series-detail CTA.

The grouping logic already exists in miniature: `selectHeroContent` (`LibraryScreenContent.kt:73-103`)
dedupes `recentlyAdded` to distinct `seriesId`s and maps them to `Series` via `seriesById`. This plan
hoists that into a reusable selector and uses it for the rail too.

## Scope

**Included:**
- A pure `selectRecentlyAddedSeries(recentlyAdded, series): List<Series>` selector (dedupe by series,
  preserve recency order).
- Recently-added section rendered as series covers in a panel/container, with `onSeriesTap`
  navigation.
- A "See all" action opening a screen that lists all recently-added series.
- The series-detail CTA reads the **first unread** volume via `selectReadTarget`.

**Excluded:**
- The series-**card** read button on the library grid ([[polish-04-series-read-affordances-plan]]).
- Cover-card badges ([[polish-03-card-badges-plan]]) and series cover selection
  ([[polish-02-series-card-cover-plan]]).

## Approach

**Selector.** `selectRecentlyAddedSeries` = map `recentlyAdded` to `seriesId` in order, `distinct()`,
`mapNotNull { seriesById[it] }` — the same shape as `selectHeroContent`'s `RecentlyAdded` branch,
extracted and unit-tested. Reconcile the existing "hide the rail when the hero is `RecentlyAdded`"
rule (the hero already shows recent *series*, so the rule still holds — keep it).

**Panel + See-all.** Replace the bare `CoverRail` of comics with a series rail wrapped in a
container: a tonal `Surface` (rounded, design-system spacing) hosting a `SectionHeader` whose trailing
slot is a "See all" text button. Tapping a cover → `onSeriesTap(series.id)`. "See all" → a new
`RecentlyAddedScreen` route showing the full set of recent series as a grid (reuses `CoverCard` +
the same selector without the `LIMIT`-bound rail truncation; a dedicated `getRecentlyAdded` with a
larger/`null` limit, or reuse the existing query and dedupe).

**Read-next on the series surface.** Point the series-detail featured CTA
(`SeriesBottomStrip` / `selectFeaturedComic`) at `selectReadTarget` so "Start" opens the **first
unread** volume rather than strictly the first tome (in-progress still wins). If
[[polish-04-series-read-affordances-plan]] hasn't landed, define `selectReadTarget` here.

## Tasks

1. Add `selectRecentlyAddedSeries` (+ unit test) and refactor `selectHeroContent`'s `RecentlyAdded`
   branch to reuse it.
2. Replace the recently-added comic rail with a **series** rail inside a panel/`Surface` container +
   `SectionHeader` with a trailing "See all" action; wire cover tap → `onSeriesTap`.
3. Add a `RecentlyAddedScreen` (+ `...ScreenContent`) showing all recent series as a grid; add its
   route to `YattaNavHost` and the "See all" navigation.
4. Repoint the series-detail CTA at `selectReadTarget` (first-unread); reuse or introduce the
   resolver per [[polish-04-series-read-affordances-plan]].
5. Strings: `library_see_all`, screen title, content-descriptions.
6. `assembleDebug`, `test`, `ktlintCheck`, manual.

## Dependencies

- Shares `selectReadTarget` with [[polish-04-series-read-affordances-plan]].

## Open questions

- "See all" as a dedicated screen (recommended) vs an in-place expand. Recommend the screen for a
  clean grid and reuse.
- How many series the inline rail shows before "See all" (recommend a soft cap, e.g. the existing
  20-row recency window deduped to series).

## Verification

- `assembleDebug` succeeds; `test` passes incl. the new selector.
- Manual: recently-added shows one cover per series in a panel; tapping opens series detail; "See
  all" lists every recent series; the series CTA opens the first unread volume (in-progress still
  takes priority).
