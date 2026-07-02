---
type: plan
feature: polish-03-card-badges
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-03-card-badges
  - polish-backlog
---

# Polish 03 — Cover Card Badges (Volume Count · Page Count · Read Check) - Plan

> Polish backlog items (§12 → Library & series): "Series volume-count indicator",
> "Volume page-count indicator", and "Read-volume checkmark badge".

## Context

`CoverCard` (`ui/designsystem/CoverCard.kt`) is the single flat cover used by the library grid, the
rails, and series detail. It already supports an `overlayTitle` bottom gradient and a bottom
`CoverProgress` bar, but has **no corner-overlay affordance**. §12 asks for three small corner
indicators, all of which are overlay chips on the cover art and all use data the app already has:

- **Series volume-count badge** — on a series card (library grid), show how many volumes the series
  contains (`Series.comicCount`, already populated by `SeriesDao`'s `comic_count`).
- **Volume page-count badge** — on a volume/comic card, show its page count (`Comic.pageCount`).
- **Read-volume checkmark badge** — in series detail, mark already-read volumes with a checkmark
  (`ComicWithProgress.progress?.completed == true`).

These three share one implementation surface — a corner overlay on `CoverCard` — so they ship
together.

A collision to respect: `ConvertibleCoverCard` (`SeriesDetailScreenContent.kt:380-424`) already
places a `MoreVert` `IconButton` at `Alignment.TopEnd`. The count badges must not fight it.

## Scope

**Included:**
- A reusable corner badge + checkmark overlay on `CoverCard`.
- Wiring: volume-count badge on the library grid series card; page-count badge on series-detail
  volume cards (incl. `ConvertibleCoverCard`); completed checkmark on read volumes in series detail.

**Excluded:**
- The bottom progress bar and overlay title (already exist).
- Any new data / schema (all three values already exist on the models).
- Badges on the hero (`HeroCarousel` is its own cinematic surface — out of scope).

## Approach

Add overlay parameters to `CoverCard` rather than a fully generic slot, so call sites stay simple
and the design stays consistent:

- `badgeLabel: String? = null` — renders a small pill at `Alignment.TopStart` (translucent scrim +
  `labelSmall`/`HankenGrotesk`). Caller formats the text, so `CoverCard` stays format-agnostic
  (the series card passes a volume-count string, the volume card passes a page-count string).
- `completed: Boolean = false` — renders a filled circular checkmark badge at `Alignment.TopEnd`.

Placement rationale: counts at **top-start**, status/actions at **top-end**. This keeps the count
badge clear of the existing `ConvertibleCoverCard` `MoreVert` (top-end) and of the completed
checkmark; a convertible *and* completed volume is rare, and when it happens the checkmark and the
overflow menu can coexist briefly or the menu yields — acceptable for a corner the user rarely hits
on a converted file.

Extract the badge composables (`CoverBadge`, `CoverCheckBadge`) into the same file or a small
`CoverBadges.kt` to keep `CoverCard.kt` under the 300-line cap.

## Tasks

1. Add `CoverBadge` (top-start pill) and `CoverCheckBadge` (top-end filled check) composables in
   `designsystem`, plus `badgeLabel: String?` and `completed: Boolean` params on `CoverCard`,
   rendered inside the cover `Box`.
2. Add string resources: `library_volume_count_badge` and `library_page_count_badge` as **plurals**
   (so "1 vol"/"3 vols", "1 page"/"210 pages"), plus a content-description for the checkmark
   (e.g. `series_volume_read_desc`).
3. Wire the library grid series card (`LibraryScreenContent.LibraryGrid`) to pass
   `badgeLabel = <volume-count plural for series.comicCount>`.
4. Wire series-detail volume cards (`SeriesDetailScreenContent`, both the `CoverCard` branch and
   `ConvertibleCoverCard`) to pass `badgeLabel = <page-count plural for comic.pageCount>` and
   `completed = cwp.progress?.completed == true`.
5. Update `CoverCard` previews to cover the badge + checkmark states.
6. `assembleDebug`; visual check at compact and expanded (tablet) window sizes.

## Verification

- `assembleDebug` succeeds; `test` passes.
- `ktlintCheck` clean; `CoverCard.kt` stays under 300 lines (extract `CoverBadges.kt` if needed).
- Manual: series cards show a volume-count badge; series-detail volume cards show a page-count badge
  and a checkmark on completed volumes; no overlap with the convert overflow menu; no hardcoded
  strings.
