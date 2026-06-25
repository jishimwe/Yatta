---
type: design
feature: library-redesign
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/library-redesign
---

# Library Redesign — Design

## What was built

Five incremental, individually-compilable layers:

### Layer 1 — Hanken Grotesk font
- `hanken_grotesk_variable.ttf` (OFL) bundled alongside Bricolage Grotesque.
- `Type.kt`: `HankenGrotesk` FontFamily wires `bodyLarge/Medium/Small` and `labelLarge/Medium/Small`; display/headline/title remain on Bricolage.
- License: `licenses/hanken-grotesque-OFL.txt`.

### Layer 2 — Design-system components
- **`YattaShapes.fab`** — `RoundedCornerShape(20.dp)` for the add button.
- **`CoverCard.overlayTitle`** — new boolean param (default `false`). When true: Bricolage SemiBold title rendered over art behind a vertical black scrim gradient. `showCaption` path unchanged.
- **`CoverRail`** — passes `overlayTitle = true` to `CoverCard`.
- **`HeroBackdrop`** (new) — shared backdrop composable: `AsyncImage` at 1.22×–1.32× scale with `blur(38.dp, Unbounded)`, seed-color glow overlay (35% alpha), top/bottom scrims fading to `background`. `rememberInfiniteTransition` drift from 1.22→1.32 (8 s, gated by `rememberIsReducedMotion()`). Optional content slot; series header fills it, carousel leaves it empty.
- **`rememberHeroHeight()`** — `(screenHeightDp * 0.30f).dp.coerceIn(220.dp, 400.dp)` — shared by carousel and series header.
- **`HeroCarousel`** (new) — `Box` with `Crossfade(settledPage) { HeroBackdrop }` + `HorizontalPager { HeroForeground }`. Auto-advance every 5.5 s (gated, paused while dragging). Dots (active = wide pill) when `pages.size > 1`. Adaptive foreground: Row (Medium/Expanded) or centered Column (Compact). Two foreground types: Tome (eyebrow "CONTINUE READING", Bricolage title, page/count subtitle, Resume pill, progress row) and SeriesPage (eyebrow per `kind`, series name, issue-count subtitle, Open pill). No shared-element key on hero cover.
- **Content model** — `HeroPage.Tome`, `HeroPage.SeriesPage`, `HeroContent(pages, kind)`, `HeroKind`.
- **`HeroSpotlight` deleted** (replaced).

### Layer 3 — Library screen
- `LibraryScreenContent`: `Scaffold` + `Column` replaced by a plain `Box`. No masthead. No bottom-right FAB.
- **Pinned cluster** (`TopOverlay`): mutually exclusive with the `DockedSearchBar`. When `!searchActive`: a `Row` at `TopEnd` (`.statusBarsPadding() + padding(Spacing.lg)`) holding translucent-circle Search + Refresh + `FloatingActionButton(shape = YattaShapes.fab, containerColor = primary)`. When `searchActive`: `DockedSearchBar` (full width, `TopCenter`) with leading back-arrow — cluster hidden.
- **Grid top padding**: cluster height measured via `onSizeChanged` → `clusterHeightPx`; grid `top contentPadding = clusterHeightDp + Spacing.sm`.
- **`selectHeroContent`** (pure, unit-tested): fallback chain `continueReading → recentlyAdded-deduped-to-series → series → null`.
- **Grid**: 5/3/2 columns (was 6/4/3); `Arrangement.spacedBy(Spacing.xl)` vertical; "Continue reading" rail removed; "Recently added" rail suppressed when `heroContent.kind == RecentlyAdded`; section header shows count ("N series"); grid cells use `overlayTitle = true`.

### Layer 3b — Series detail header
- **`selectFeaturedComic`** (pure, unit-tested): in-progress (`page > 0`, not completed) most recent by `lastReadAt`, else first tome, else null. Replaces `firstUnread` — intentional "resume where you left off" shift.
- **`SeriesHeader`**: uses `HeroBackdrop` (featured cover + its seed color). Foreground: `Row` (thumbnail + editorial column). Thumbnail carries `series-cover-$seriesId` shared element. Text: Hanken eyebrow ("CONTINUE READING" / "SERIES"), Bricolage series name, issue-count subtitle, orange pill CTA ("Continue Reading" / "Start Reading"). Progress row shown when in-progress.
- Tomes grid: `GridCells.Adaptive(168.dp)`, `Arrangement.spacedBy(Spacing.lg)` both axes, `contentPadding = PaddingValues(Spacing.lg)`.

### Layer 4 — Quality
- `LibrarySelectorsTest`: 14 unit tests covering `selectHeroContent` (null, ContinueReading, RecentlyAdded with dedupe, fall-through when series not found, Library, priority ordering) and `selectFeaturedComic` (null, no-progress, prefers in-progress, most-recent by lastReadAt, ignores completed, falls back to first).
- `ktlintCheck` clean. `assembleDebug` successful.

## Key decisions

| Decision | Rationale |
|---|---|
| Crossfade backdrop + sliding pager | Blurred images dissolve cleanly; a sliding blur looks cheap. Foreground stays in the pager so drag tracks the finger. |
| `Box` stacking instead of Scaffold | Pinned cluster needs to float over the grid (including the hero); Scaffold's `innerPadding` would leave a static gap. |
| Cluster height via `onSizeChanged` | Avoids a hardcoded magic-number top offset that would break under different status-bar heights or font scales. |
| `TopOverlay` as mutually exclusive modes | Prevents z-fighting between search bar and cluster; clear UX with no ambiguous stacking. |
| `selectFeaturedComic` replaces `firstUnread` | "Resume where you left off" is a stronger CTA than "start the next unread issue". |
| 5/3/2 column grid | ~20% wider covers without losing horizontal breathing room; larger covers are more scannable on all screen sizes. |
| No shared element on hero cover | The hero and the grid cell show the same series simultaneously; duplicate shared-element keys produce ambiguous matches. |
