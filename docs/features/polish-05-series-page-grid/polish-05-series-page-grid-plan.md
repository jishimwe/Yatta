---
type: plan
feature: polish-05-series-page-grid
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-05-series-page-grid
  - polish-backlog
---

# Polish 05 — Series Detail Page-Grid Screen + Open-at-Page Nav - Plan

> Polish backlog item (§12 → Library & series): "Series detail — card vs. page-grid split".

## Context

§12 wants, on series detail, **two distinct targets** per volume: tapping the volume card
starts/continues reading (today's `onComicTap` → reader); a *separate* button opens a **page-grid
screen** for that volume, scrolled so the current (or first) page is in view.

The grid body already exists. In `PageSelector.kt` the in-reader expandable grid is built from two
**`private`** composables — `ExpandedGrid` and `PageThumbnailCell` — written against a
source-agnostic seam: `pageCount`, `currentPage`, `onSeekTo`, `thumbnailFile: suspend (Int) -> File?`,
and `comicKey`. §12 explicitly says to **extract that as a shared component rather than rebuilding**.

The standalone screen only needs the plumbing the reader gets for free:
- a **thumbnail provider for a not-currently-open comic** — build the comic's `ComicSource`
  (`ComicSourceFactory`) off-screen and feed `ComicSource.pageThumbnail` through the same
  `PageThumbnailStore` the reader uses (256-px JPEGs, 32 MB LRU; see [[page-thumbnails-design]]);
- `currentPage` from `ReadProgress` (joined per comic, as `ComicWithProgress.progress?.page`);
- a **new "open reader at page N" navigation capability** — the reader route
  (`Routes.READER_PATTERN` in `YattaNavHost.kt`) has `uri` / `isFolder` / `coverPath` / `comicHash`
  but **no start-page argument** today; it always resumes from saved progress.

## Scope

**Included:**
- Extract the page-thumbnail grid (`ExpandedGrid` + `PageThumbnailCell`) into a shared composable
  reused by both `PageSelector` and the new screen.
- A `SeriesPageGridScreen` + ViewModel for a not-open comic (page count, current page, thumbnail
  provider, seed color).
- A reader-route `startPage` argument honored by `ReaderViewModel` (overrides resume for the initial
  page only).
- Series detail: a per-volume button that opens the page-grid screen; the card tap keeps
  starting/continuing reading.

**Excluded:**
- Any change to the in-reader `PageSelector` behavior (pure refactor to the shared component).
- Page filters, bookmarks, metadata (other Phase 5 plans).

## Approach

**1. Extract the shared grid.** Move `ExpandedGrid` + `PageThumbnailCell` into a public
`PageThumbnailGrid` composable (e.g. `ui/reader/PageThumbnailGrid.kt`) keeping the exact seam
(`pageCount`, `currentPage`, `thumbnailFile`, `comicKey`, `seedColor`, `onSeekTo`, optional
`onCollapse`). `PageSelector`'s `ExpandedGrid` becomes a thin caller. The reader path must stay
byte-for-byte equivalent — verify with the existing reader before adding the new screen.

**2. Reader `startPage` arg.** Add `ARG_START_PAGE` (nullable `Int`, default absent → resume) to
`Routes.READER_PATTERN` and `Routes.reader(...)`; thread it into `ReaderScreen` → `ReaderViewModel`,
which uses it as the initial page **only when present**, otherwise keeps the existing resume-from-
`ReadProgress` behavior.

**3. `SeriesPageGridViewModel`** (Hilt, `SavedStateHandle` carrying the comic id): loads the `Comic`
(`pageCount`, `comicHash`, `fileUri`, `format`) and its `ReadProgress.page` (`currentPage`), builds a
`ComicSource` via `ComicSourceFactory`, and exposes `thumbnailFile(index)` backed by
`PageThumbnailStore` keyed by `comicHash` (same store/key the reader uses, so thumbnails are shared,
not regenerated). Seed color from the cover via the palette cache.

**4. `SeriesPageGridScreen` / `SeriesPageGridScreenContent`** render the shared `PageThumbnailGrid`
full-screen with a title bar (volume label) and a back action; `onSeekTo(page)` navigates to the
reader at that page (push). Initial scroll uses `currentPage` (the shared grid already
`scrollToItem(currentPage)`).

**5. Series detail split.** On each volume card in `SeriesDetailScreenContent`, add a distinct
"page grid" affordance (a small grid icon button, separate from the card tap and from the
[[polish-03-card-badges-plan]] badges) → navigate to the page-grid route. The card tap keeps
`onComicTap` → reader (resume).

**6. Routes.** Add `library/series/{seriesId}/pages/{comicId}` → `SeriesPageGridScreen`; wire both it
and the new reader `startPage` arg in `YattaNavHost`.

## Tasks

1. Extract `PageThumbnailGrid` + `PageThumbnailCell` to a shared file; repoint `PageSelector`;
   `assembleDebug` and confirm the in-reader grid is unchanged.
2. Add the reader `startPage` arg (route + `Routes.reader` + `ReaderScreen`/`ReaderViewModel` initial
   page); default path still resumes. `assembleDebug`.
3. `SeriesPageGridViewModel` (comic load, `currentPage` from progress, `ComicSource` + thumbnail
   provider via `PageThumbnailStore`, seed color). `assembleDebug`.
4. `SeriesPageGridScreen` + `...ScreenContent` using the shared grid; `onSeekTo` → reader at page.
   `assembleDebug`.
5. Series-detail per-volume page-grid button + route wiring in `YattaNavHost`. `assembleDebug`.
6. Tests: `SeriesPageGridViewModel` (Turbine) for page count / current page / target page mapping;
   keep the existing `PageThumbnailStore` tests green. `ktlintCheck`.
7. Manual: open the page grid for an in-progress volume → it scrolls to the current page; tap a page
   → reader opens at that page; tapping the card still resumes.

## Dependencies

- Reuses `ComicSource` / `ComicSourceFactory`, `PageThumbnailStore`, `ReadProgress`,
  `CoverPaletteCache` — **no new libraries**.

## Open questions

- Route by `comicId` (detail has it) vs `comicHash` (the thumbnail store keys by hash). Recommend
  passing `comicId` in the route and reading `comicHash` in the VM.
- Whether "open at page" pushes a new reader entry or replaces the grid in the back stack
  (recommend push: grid → reader, back returns to the grid).
- Placement of the per-volume grid button vs the read affordance and badges (recommend a small grid
  icon distinct from the card tap; confirm on device).

## Verification

- `assembleDebug` succeeds after each task; `test` passes.
- Manual: in-reader page grid unchanged after the extraction; series-detail page grid opens scrolled
  to the current page, thumbnails decode lazily (no OOM, no full-archive load), and a tap opens the
  reader at the chosen page; the card tap still starts/continues reading.
