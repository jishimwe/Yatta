---
type: plan
feature: library-redesign
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/library-redesign
---

# Library Redesign - Plan

## Context

The Claude Design mockup `Yatta Library.dc.html` (project `a407058f…`) reimagines the library home
screen around a **parallax cover carousel** instead of the current static hero. The data and state
layer already supports everything the design needs — `LibraryViewModel` exposes `continueReading`,
`recentlyAdded`, and `series`, and cover-color extraction already exists (`rememberCoverSeedColor`
+ `CoverPaletteCache`). So this is almost entirely a **UI + design-system** change: no Room,
repository, or ViewModel data-flow changes.

Design deltas vs. today:
- A full auto-advancing **carousel** in the hero slot with a blurred, drifting cover backdrop,
  seed-color glow, dots, prev/next, and a CTA — replacing the static `HeroSpotlight`. Its content
  follows a fallback chain (`selectHeroContent`): in-progress **tomes** ("Continue reading") if any,
  else a **series**-level carousel of recently-added series ("Recently added"), else a series-level
  carousel of the whole library ("Your library"). So the hero is populated whenever the library has
  any content; tome pages open the reader (Resume), series pages open series detail (Open).
- Cover cards show the **title overlaid on the art** (gradient scrim) in rails and the series grid —
  not as a caption below.
- No "Library" masthead; a **pinned top-right floating action cluster** over the hero holding
  **search + menu + add**. The add (+) action lives in this same cluster as a **rounded-square orange
  (20dp)** accent button — there is no separate bottom-right FAB. Search/menu are translucent
  circular buttons. The cluster is pinned (not inside the scrolling hero) so it stays reachable when
  scrolled, when no comic is in progress, and in the empty state.
- A second typeface, **Hanken Grotesque**, for body/labels/eyebrows (paired with Bricolage).
- The **series detail header** gets the same hero treatment — a blurred, drifting cover backdrop
  with seed-color glow + scrims, and an editorial foreground (eyebrow + Bricolage title + pill CTA) —
  so both heroes share one visual language.

## Scope

**Included:**
- The library home screen (`LibraryScreenContent` and the design-system components it uses).
- New `HeroCarousel` and a shared `HeroBackdrop` building block; `CoverCard` overlay-title mode;
  `CoverRail` update; FAB shape.
- Restyle the **series detail header** (`SeriesHeader` in `SeriesDetailScreenContent.kt`) to reuse
  `HeroBackdrop` + the editorial foreground treatment.
- Add Hanken Grotesque font + typography wiring.

**Excluded:**
- The reader screen (untouched).
- Any Room / repository / ViewModel data-flow changes (already sufficient).

## Approach

Confirmed decisions: **add Hanken Grotesque** (bundled OFL variable TTF); hero uses **16dp gutters**
(rounded-corner card), not true edge-to-edge. To keep the two heroes consistent and DRY, extract the
backdrop (blurred cover + seed-color glow + scrims + reduced-motion-gated drift) into a reusable
`HeroBackdrop` composable that both `HeroCarousel` (per page) and `SeriesHeader` consume. Implement in
incremental, compilable layers (`assembleDebug` after each), per process.md.

## Tasks

### Layer 1 — Font asset + typography
- Download the Hanken Grotesque variable TTF (OFL) to
  `app/src/main/res/font/hanken_grotesk_variable.ttf` (lowercase, no axis brackets in the filename).
  Add its license at `licenses/hanken-grotesque-OFL.txt` (mirrors the Bricolage license).
- `ui/theme/Type.kt`: add a `HankenGrotesk` `FontFamily` (Normal/Medium/SemiBold/Bold); point
  `bodyLarge/Medium/Small` and `labelLarge/Medium/Small` at Hanken (keep current sizes/weights and
  `labelSmall` tracking). Keep display/headline/title on Bricolage.

### Layer 2 — Design-system components (`ui/designsystem/`)
1. `YattaShapes.kt` — add `val fab = RoundedCornerShape(20.dp)`.
2. `CoverCard.kt` — add `overlayTitle: Boolean = false`. When true, render the title over the bottom
   of the art with a vertical scrim gradient (Bricolage SemiBold) instead of the below-art caption.
   Existing call sites unaffected (series detail passes no caption; preview keeps caption path).
   Keep the existing bottom-edge `CoverProgress` bar.
3. `CoverRail.kt` — switch its `CoverCard` to `overlayTitle = true`.
4. `HeroBackdrop.kt` (new, shared) — the reusable backdrop: blurred `AsyncImage` of a cover
   (`Modifier.blur(38.dp)`, API 34 safe) + seed-color glow overlay + top/bottom scrims fading to
   `background`; reduced-motion-gated drift (`rememberInfiniteTransition` scale ~1.22→1.32 + slight
   translate). **Even with drift off (reduced motion), hold a static ~1.22× over-scale — not 1.0× —
   and/or pass `BlurredEdgeTreatment.Unbounded`**: blur on an exactly-box-sized image leaves a faded
   transparent halo at the edges, and over-scaling clips that feathered border outside the box. Takes
   `coverPath`, `seedColor`, and an **optional** content slot. `SeriesHeader` fills
   the slot (stacks its foreground on top); `HeroCarousel` leaves it empty and renders the backdrop as
   a bare layer (it stacks its own sliding foreground above, see §5).
5. `HeroCarousel.kt` (new) — a **`Box` stacking a crossfading backdrop behind a `HorizontalPager`
   foreground**, over a heterogeneous `HeroContent.pages`. The structure (decided deliberately: a pager
   *slides* its children, so the backdrop is pulled out of the pager to make it *dissolve* instead — a
   blurred image reads as premium dissolving, cheap sliding, while the foreground stays in the pager so
   swipe still tracks the finger):
   ```
   val heroHeight = (LocalConfiguration.current.screenHeightDp * 0.30f)
       .dp.coerceIn(220.dp, 400.dp)                          // 30% of window height, clamped — adapts
   Box(Modifier.height(heroHeight)) {                        //   across phone/tablet, never degenerate
       Crossfade(targetState = pagerState.settledPage) { p ->//   A pager in a LazyVerticalGrid item has
           HeroBackdrop(pages[p].coverPath, seed)            //   unbounded vertical constraints, so the
       }                                                     //   height MUST resolve to a concrete dp:
       HorizontalPager(state = pagerState) { p ->            //   fillMaxHeight(0.3f) is a no-op here
           HeroForeground(pages[p])                          //   (no bounded parent to take 30% of).
       }
   }
   ```
   Height is **30% of the window height** (`LocalConfiguration.current.screenHeightDp`), clamped to
   `220.dp..400.dp` so it stays usable on short landscape windows and doesn't over-grow on large
   tablets — not a fixed dp. Self-balances with the adaptive foreground (taller portrait windows pair
   with the centered column; shorter landscape windows pair with the row). Reuse the same computed
   height for `SeriesHeader` (Layer 3b) so both heroes match — e.g. a small `rememberHeroHeight()`
   helper in `designsystem`.
   Keep the foreground a slide (not a crossfade): mid-drag, crossfading the foreground would show two
   text blocks at ~50% alpha (a muddy double-exposure).
   - **Content model + selector** (pure, unit-tested in Layer 4): a `HeroPage` sealed type —
     `Tome(ComicWithProgress)` and `SeriesPage(Series)`, each exposing a `coverPath` — and
     `selectHeroContent(continueReading, recentlyAdded, series): HeroContent?` implementing the
     fallback chain: in-progress tomes; else recently-added comics deduped to their `Series`
     (`recentlyAdded.map { it.comic.seriesId }.distinct().mapNotNull { id -> series by id }`, falling
     through to the next tier if that derived list is empty); else the full `series` list; else
     `null`. `HeroContent` carries the page list + a `kind` (drives eyebrow + CTA wording). Types live
     with `HeroCarousel` in `designsystem`; the `selectHeroContent` join lives in `ui/library` (it
     joins the screen's three lists).
   - Backdrop, auto-advance, nav: the `Crossfade` backdrop dissolves on `settledPage` change, its
     `coverPath` + `rememberCoverSeedColor` taken from the settled page; auto-advance every 5.5s via
     `LaunchedEffect` (gated by reduced motion, paused while dragging, wraps `(page + 1) % size`);
     prev/next call `animateScrollToPage`. Dots + auto-advance + prev/next are suppressed when there is
     a single page.
   - Foreground adaptive via `currentWindowAdaptiveInfo`: row (Expanded/Medium) vs centered column
     (Compact), split into two private foreground composables (also keeps the file near the 300-line
     guideline):
     - **Tome** page → eyebrow "CONTINUE READING", Bricolage title, subtitle, **Resume** pill
       (`onComicTap` → reader), `CoverProgress` + page/percent labels.
     - **Series** page → eyebrow ("RECENTLY ADDED" / "YOUR LIBRARY" per `kind`), Bricolage series
       name, "N issues" subtitle, **Open** pill (`onSeriesTap` → series detail); no progress bar.
     Eyebrow is Hanken 700, `letterSpacing = 0.24.em`, primary.
   - Do **not** reuse the grid's `series-cover-${id}` shared-element key on series hero pages — the
     same series is shown simultaneously in the grid below, and a duplicate key produces an ambiguous
     shared-element match. The hero cover has no shared element (the grid cell stays canonical).
   - Dots from pager state (active = wide pill). (Search/menu/add are NOT in the carousel — they live
     in the pinned cluster in Layer 3, so they stay reachable independent of hero content.)
6. Delete `HeroSpotlight.kt` (untracked WIP, superseded by `HeroCarousel`).

### Layer 3 — Library screen (`ui/library/LibraryScreenContent.kt`)
- Remove the `Masthead` row and the bottom-right Scaffold `FloatingActionButton`. The `Loaded` (and
  `Empty`) branch becomes a `Box(Modifier.fillMaxSize())` that stacks, bottom→top: **(1) the grid,
  (2) the pinned cluster, (3) the search overlay** — no more `Column`.
- **Pinned top-right cluster** — a `Row` aligned `Alignment.TopEnd` with `.statusBarsPadding()` +
  `padding(Spacing.lg)`, holding `search` · `menu` · `add`. Pinned to the `Box` (not scrolled with the
  grid) so it stays reachable when scrolled, when there's no hero, and in the empty state.
  - search (translucent circular) → sets `searchActive = true`.
  - menu (translucent circular) → existing rescan (`onRescan`).
  - add (orange `YattaShapes.fab`, `containerColor = primary`) → `onAddLibraryRoot`.
  - Shown in both `Loaded` and `Empty` (empty-state hint updated to point at the top-right + button).
- **Search vs. cluster — z-order/placement (resolved):** activating search is a **mode switch, not an
  overlay-over-overlay**. When `searchActive`, render the `DockedSearchBar` in the top region (full
  width, `.statusBarsPadding()` + horizontal `Spacing.lg`, aligned `TopCenter`) **and hide the
  cluster**; the search bar owns the top and carries its own close (leading back icon → `searchActive
  = false`). The cluster and the search bar are therefore **never on screen together** — no overlap,
  no z-fighting. When inactive, the cluster shows and the search bar is gone.
- **Grid top padding derived from cluster height (no magic number):** measure the cluster via
  `onSizeChanged` → `clusterHeightDp` (because the cluster carries `.statusBarsPadding()`, the measured
  height already includes the status-bar inset), and set the grid's top `contentPadding =
  clusterHeightDp + Spacing.sm` so the first item (scan banner / hero) clears the pinned cluster
  instead of rendering behind it. The grid still draws edge-to-edge under the status bar so the
  translucent cluster floats over scrolling content.
- One `LazyVerticalGrid` with horizontal `contentPadding = Spacing.lg` (16dp gutters) and the
  cluster-derived top padding above:
  scan-banner item → `HeroCarousel(heroContent)` (from `selectHeroContent(...)`) →
  `CoverRail("Recently added")` **unless `heroContent.kind == RecentlyAdded`** (the hero already shows
  those series — avoid duplicating the rail) → `SectionHeader("${series.size} series")` → series cells
  `CoverCard(overlayTitle = true, …)` keeping the `series-cover-${id}` shared-element key. **Columns
  drop one tier — `6 / 4 / 3` → `5 / 3 / 2` — for ~20% larger covers** (Expanded 6→5 is exactly +20%;
  the smaller breakpoints get a bit more, intentional since smaller screens warrant proportionally
  larger covers). **Breathing space:** vertical `Arrangement.spacedBy(Spacing.xl)` (24dp between rows),
  horizontal stays `Spacing.lg` (16dp) so the wider cards don't lose width to gutters. Because the
  fallback chain keeps the hero populated whenever any content exists, there is no empty-pager case
  here (a truly empty library renders the `Empty` state, which has no grid). The `Library`-tier hero
  spotlights series that also appear in the grid below — an intentional spotlight, not a bug.
- The old separate "Continue reading" rail (`continueReading.drop(1)`, `LibraryScreenContent.kt:230-239`)
  is **intentionally removed** — all in-progress comics now surface in the carousel instead.

### Layer 3b — Series detail header (`ui/library/SeriesDetailScreenContent.kt`)
- **Featured tome**: the header features one comic — the tome **currently being read**
  (`progress != null && !completed && page > 0`, most recent by `lastReadAt` if several), else the
  **first tome** (`comics.firstOrNull()`, the existing order). This featured comic's cover drives the
  backdrop, seed color, foreground cover thumb, and the CTA target — replacing the generic
  `series.coverThumbPath`. (Reuse/replace the current `firstUnread` selection with this `featured`.)
  - **Intentional behavior change (not a restyle side effect):** today `firstUnread`
    (`SeriesDetailScreenContent.kt:87-91`) opens the first *never-opened-or-page-0* issue; the CTA now
    opens the *in-progress* tome (`page > 0`), falling back to the first tome. This is a deliberate
    "resume exactly where you left off" shift — the button reopens the issue you're mid-way through
    rather than jumping to the next pristine one. Extract the selection as a pure
    `selectFeaturedComic(comics): ComicWithProgress?` so the branch logic is unit-testable (see
    Layer 4).
- Restyle `SeriesHeader` to use `HeroBackdrop` (featured cover + its `seedColor` via
  `rememberCoverSeedColor`) instead of the current flat vertical gradient.
- Keep the `series-cover-$seriesId` shared-element key on the foreground cover; when the featured
  tome differs from the grid's series cover the shared element simply crossfades between the two
  (acceptable; identical when featured = first tome).
- Restyle the text block to match the carousel: eyebrow (e.g. "CONTINUE READING" when in progress
  else "SERIES"), series name in Bricolage, issue-count subtitle, and the Continue/Start Reading
  button as an orange pill matching the Resume CTA, opening the **featured** tome.
- **Tomes grid sizing** (match the library grid's bigger-cover/breathing-space treatment): the tomes
  `LazyVerticalGrid` goes `GridCells.Adaptive(minSize = 140.dp)` → **`168.dp`** (+20%), its
  `Arrangement.spacedBy(Spacing.sm)` (8dp) → **`Spacing.lg`** (16dp) both axes, and
  `contentPadding = PaddingValues(Spacing.md)` (12dp) → **`Spacing.lg`** (16dp) so it shares the
  library's 16dp gutters.
- Keep existing data/callbacks (`series`, `comics`, `onComicTap`). No data-layer changes.

### Layer 4 — Quality + tests
- `LibraryViewModel` unchanged → `LibraryViewModelTest` should still pass; run `test`.
- Unit-test the two pure selectors — the main new logic:
  - `selectHeroContent` — the fallback chain (continue-reading → recently-added-series → library →
    null), plus the dedupe-to-series and fall-through-when-the-derived-list-is-empty edges.
  - `selectFeaturedComic` (Layer 3b) — in-progress (`page > 0`) most-recent-by-`lastReadAt` wins;
    falls back to first tome; empty list → null.
  `ktlintFormat`/`ktlintCheck` clean, `assembleDebug`, `test`.

### Layer 5 — Docs
- Update this plan's status and write `docs/features/library-redesign/library-redesign-design.md`.
- Update `CLAUDE.md` "Current Status" and the memory index.

## Dependencies
- New bundled asset only: Hanken Grotesque variable TTF (OFL). No Gradle/version-catalog changes.

## Verification
- `assembleDebug` succeeds after each layer; `ktlintCheck` + `test` clean at the end.
- Manual (tablet/emulator, dark theme): carousel auto-advances through in-progress comics with a
  drifting blurred backdrop + seed-color glow; dots/prev/next/swipe navigate; Resume opens the
  reader; rails and series cards show overlaid titles; series cards show progress bars; the top-right
  pinned cluster shows search + menu + a rounded-square orange add button (and stays visible when
  scrolled and in the empty state); search opens search; reduced-motion disables drift + auto-advance.
- Manual: opening a series shows its detail header with the same blurred drifting backdrop +
  seed-color glow + pill CTA, and the cover shared-element transition still animates from the grid.
