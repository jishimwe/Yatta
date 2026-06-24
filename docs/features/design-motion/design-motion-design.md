---
type: design
feature: design-motion
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/design-motion
---

# Design Consolidation & Motion — Design Doc

## What Was Built

Phase 3 delivered all five sub-milestones across two sessions.

### 3a — Design-system foundation

New tokens and primitives under `ui/designsystem/`:

| File | Contents |
|------|----------|
| `Spacing.kt` | `xs` 4 dp → `xxxl` 48 dp |
| `YattaShapes.kt` | `cover` 12 dp, `chip` 8 dp, `card` 16 dp; `Elevation` object |
| `Motion.kt` | Named `SpringSpec<Float>`: `spatial` (300 stiffness), `effects` (400), `fast` (MediumLow) |
| `LocalReducedMotion.kt` | `compositionLocalOf { false }`; `rememberIsReducedMotion()` reads `ANIMATOR_DURATION_SCALE` |

`res/font/bricolage_grotesque_variable.ttf` — Bricolage Grotesque variable font (OFL).  
`ui/theme/Type.kt` — `BricolageGrotesque` FontFamily applied to display/headline/title styles.  
`ui/theme/Color.kt` — new brand palette with light/dark/high-contrast schemes.  
`ui/theme/Theme.kt` — reads `UiModeManager.contrast` (API 34+) for high-contrast; provides `LocalReducedMotion`.

**Key decision**: `MotionScheme.expressive()` is `internal` in material3 1.4.0 (not merely experimental) — it cannot be accessed even with `@OptIn`. The `Motion.kt` spring specs serve the same purpose independently.

### 3b — Cover-driven theming

`ui/designsystem/CoverPaletteCache.kt` — `@Singleton` LRU (64 entries) backed by a pure-Kotlin `LinkedHashMap`; `BitmapFactory` + AndroidX Palette; suspend `seedColorFor(path)`.

`ui/designsystem/CoverSeedColor.kt` — `rememberCoverSeedColor(coverPath, paletteCache)` composable.

`SeriesDetailViewModel` now exposes `paletteCache: CoverPaletteCache` (Hilt-injected). `SeriesHeader` applies a vertical gradient tinted by the extracted seed color.

### 3c — Elevated grid + home rails

New composables:

| Composable | File | Purpose |
|-----------|------|---------|
| `CoverCard` | `ui/designsystem/CoverCard.kt` | Cover image, scrim, ProgressRing, title; shared-element capable |
| `ProgressRing` | `ui/designsystem/ProgressRing.kt` | `CircularProgressIndicator` overlay; hidden at 0 |
| `SectionHeader` | `ui/designsystem/SectionHeader.kt` | Title row + optional action button |
| `EmptyState` | `ui/designsystem/EmptyState.kt` | Icon + title + optional subtitle |
| `CoverRail` | `ui/designsystem/CoverRail.kt` | Titled horizontal `LazyRow`; hidden when empty |

`ComicDao` — added `getRecentlyAddedComics` and `getInProgressComics` flows.  
`LibraryRepository` — added `getContinueReading` / `getRecentlyAdded` delegating to DAO flows.  
`LibraryViewModel` — 4-flow `combine` producing `continueReading` and `recentlyAdded` lists on `LibraryUiState.Loaded`.  
`LibraryScreenContent` — `LazyVerticalGrid` with `GridItemSpan(columns)` full-width slots for rails and header.

### 3d — Motion & shared elements

`ui/designsystem/SharedTransitionLocals.kt` — `LocalSharedTransitionScope` and `LocalAnimatedVisibilityScope` composition locals.

`YattaNavHost` wraps `NavHost` in `SharedTransitionLayout`, provides `LocalSharedTransitionScope` (outer), `LocalAnimatedVisibilityScope` (per-composable).

Shared-element keys:
- Library grid → series detail: `"series-cover-{seriesId}"`
- Series detail / library rail → reader: `"comic-cover-{comicHash}"`

Reader route extended with `ARG_COVER_PATH` and `ARG_COMIC_HASH` query params; `ReaderScreenContent` shows a static `CoverOverlay` during Loading state as the shared-element landing surface.

Haze 1.6.7 (`dev.chrisbanes.haze:haze` + `haze-materials`) backs the reader chrome:
- `hazeSource(state)` on the scrollable page container
- `hazeEffect(state, style = HazeStyle(blurRadius = 24.dp, tints = [HazeTint(Black, 0.55)], noiseFactor = 0f))` on the control bars

`ReaderTopBar` / `ReaderBottomBar` use `fadeIn + slideInVertically(spring<IntOffset>())` (degrading to `tween(150)` fade when `LocalReducedMotion`).

**Key API notes**:
- Haze 1.2+ renamed `haze`/`hazeChild` → `hazeSource`/`hazeEffect`; the `blurEffect { }` DSL is 2.x-only; used `HazeStyle(...)` constructor directly.
- `sharedElement` named parameter is `sharedContentState`, not `state`.
- `slideInVertically` / `slideOutVertically` require `FiniteAnimationSpec<IntOffset>`, not `SpringSpec<Float>` — used `spring<IntOffset>(...)` inline.

### 3e — Accessibility & docs

`LocalReducedMotion` degrades all slide/spring transitions to short fades.  
High-contrast detection via `UiModeManager.contrast >= 0.5f` selects `LightHighContrastColorScheme` / `DarkHighContrastColorScheme`.  
`LibraryViewModelTest` extended with stubs for `getContinueReading` / `getRecentlyAdded` (empty flows) so the 4-flow `combine` emits in tests.

## File Map

```
app/src/main/java/com/jpishimwe/yatta/
├── ui/
│   ├── designsystem/
│   │   ├── Spacing.kt                  NEW
│   │   ├── YattaShapes.kt              NEW
│   │   ├── Motion.kt                   NEW
│   │   ├── LocalReducedMotion.kt       NEW
│   │   ├── SharedTransitionLocals.kt   NEW
│   │   ├── CoverPaletteCache.kt        NEW
│   │   ├── CoverSeedColor.kt           NEW
│   │   ├── CoverCard.kt                NEW
│   │   ├── ProgressRing.kt             NEW
│   │   ├── SectionHeader.kt            NEW
│   │   ├── EmptyState.kt               NEW
│   │   └── CoverRail.kt                NEW
│   ├── theme/
│   │   ├── Color.kt                    REWRITTEN
│   │   ├── Type.kt                     REWRITTEN
│   │   └── Theme.kt                    REWRITTEN
│   ├── library/
│   │   ├── LibraryViewModel.kt         MODIFIED (rails)
│   │   ├── LibraryScreen.kt            MODIFIED (onComicTap sig)
│   │   ├── LibraryScreenContent.kt     REWRITTEN (CoverCard, rails)
│   │   ├── SeriesDetailViewModel.kt    MODIFIED (paletteCache)
│   │   ├── SeriesDetailScreen.kt       REWRITTEN
│   │   └── SeriesDetailScreenContent.kt REWRITTEN (shared-element header)
│   ├── reader/
│   │   ├── ReaderScreen.kt             REWRITTEN (coverThumbPath/hash)
│   │   ├── ReaderScreenContent.kt      REWRITTEN (CoverOverlay, hazeState)
│   │   ├── ReaderControlSurface.kt     NEW (Haze glass bars)
│   │   └── SinglePager.kt              NEW (hazeSource on pagers)
│   └── navigation/
│       └── YattaNavHost.kt             REWRITTEN (SharedTransitionLayout)
├── data/
│   ├── LibraryRepository.kt            MODIFIED (rail queries)
│   └── local/
│       └── ComicDao.kt                 MODIFIED (rail DAO queries)
app/src/main/res/font/
└── bricolage_grotesque_variable.ttf    NEW
licenses/
└── bricolage-grotesque-OFL.txt         NEW
gradle/libs.versions.toml               MODIFIED (haze 1.6.7)
app/build.gradle.kts                    MODIFIED (haze deps)
app/src/test/.../LibraryViewModelTest.kt MODIFIED (rail flow stubs)
```

## Constraints & Decisions

| Decision | Reason |
|----------|--------|
| `MotionScheme` removed | `internal` in material3 1.4.0, not accessible |
| Haze 1.6.7 (not 2.x) | 2.x was not released yet; `HazeStyle(...)` constructor used directly |
| `spring<IntOffset>` for slide specs | `slideInVertically` requires `FiniteAnimationSpec<IntOffset>`, not `SpringSpec<Float>` |
| `CoverPaletteCache` as `@Singleton` | Process-level LRU; safe to share across ViewModels |
| `onComicTap: (ComicWithProgress)` | Carries `comicHash` + `coverThumbPath` needed for shared-element key and reader entry |
| `LocalSharedTransitionScope` nullable | Composables that don't live inside `SharedTransitionLayout` (previews, tests) still work |
