---
type: design
feature: motion-grounding
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/motion-grounding
---

# Motion Grounding — Design

## Overview

One pass over every animation in the app, closing out the four root causes identified in
[[motion-grounding-plan]]: the shared-element corner pop, the visible "hole" at flight source/
destination, the hero carousel's naked arrival, and the absence of one motion grammar tying
everything together. `Motion.kt` grew typed variants for every shape animations actually need
(`Rect`, `IntOffset`, `IntSize`, `Color`, `Dp`), a new `CoverSharedElement.kt` helper and
`YattaTransitions.kt` object became the single entry points every call site converges on, and a
sweep replaced every remaining ad-hoc `tween` in `ui/` with one of the two.

## What was built

- `ui/designsystem/Motion.kt`: five typed spring variants alongside the original three
  (`spatial`/`effects`/`fast`) — `spatialRect` (shared-element `BoundsTransform`),
  `spatialIntOffset` (slides), `effectsIntSize`, `effectsColor` (cover-seed arrival),
  `fastDp` (scrub-rail thickness). All derived from the same two stiffness constants so tuning
  stays one-file; `MotionTest.kt` asserts the sharing.
- `ui/designsystem/YattaTransitions.kt` (new): `routeEnter/routeExit/routePopEnter/routePopExit`
  (fast `Motion.effects` fade-through, no reduced-motion branch needed — it's already the
  degraded form), `overlayEnter/overlayExit` (same, for the reader's black backdrop),
  `chromeIn/chromeOut` (`@Composable`, fade + slide on `Motion.effects`/`spatialIntOffset`,
  collapsing to a `tween(150)` fade under `LocalReducedMotion`).
- `ui/designsystem/CoverSharedElement.kt` (new): `Modifier.coverSharedElement(key, shape)` — the
  one shared-element endpoint for cover art. Applies `Motion.spatialRect` as the bounds transform
  and `OverlayClip(shape)` as the in-flight clip, then the same `shape` as the resting clip
  *after* the shared element, so flight and rest are provably the same shape. No-ops to a plain
  `.clip(shape)` when the key is null, a transition scope is missing, or reduced motion is on.
  Four endpoints converge on it: `CoverCard`, `SeriesHeader`, `HeroCoverThumb`, and the reader's
  `CoverOverlay`.
- `ui/navigation/YattaNavHost.kt`: explicit `enterTransition`/`exitTransition`/
  `popEnterTransition`/`popExitTransition` on `NavHost` from `YattaTransitions.route*`, replacing
  navigation-compose's 700 ms default cross-fade. The reader-overlay `AnimatedContent`'s
  `transitionSpec` dropped its `scaleIn(0.92f)` (which fought the shared element as a second
  spatial system) in favor of `overlayEnter`/`overlayExit` — a plain fast fade.
- `ui/reader/ReaderScreenContent.kt`: the `Loading`/`Loaded`/`Error` `when` is now inside an
  `AnimatedContent` keyed on `state::class` (not `state` itself — `Loaded` is a data class that
  changes every page turn) with a `Motion.effects` crossfade, so the cover melts into page 1
  instead of a hard cut. `CoverOverlay` switched from `ContentScale.Fit` against the full screen
  to `ContentScale.Crop` inside a `fillMaxHeight().aspectRatio(2f/3f)` box, so the flight's
  framing never changes at hand-off.
- `ui/reader/ReaderGestureState.kt`: new `suspend fun commitExit()` — animates `exitProgress` from
  its current value to 1 on `Motion.spatial`, then fires `onDismiss`. Wired to `ReaderTopBar`'s
  back circle and to `PredictiveBackHandler`'s commit branch (replacing a direct `onBack()` call),
  so button-back, gesture-back, and drag-down all play the same recede.
- `ui/library/LibraryScreenContent.kt`: `LibraryUiState`'s `when` moved inside an `AnimatedContent`
  (keyed on `it::class`) with a `Motion.effects` crossfade; `Loading` replaced its spinner with a
  new `LibrarySkeleton()` — a dim hero-height block plus three card-shaped placeholders — so the
  page's architecture is stable from frame one.
- `ui/designsystem/HeroBackdrop.kt`: `AsyncImage` now loads via an `ImageRequest` with
  `.crossfade(200)` instead of popping in on decode.
- `ui/designsystem/CoverPaletteCache.kt` / `CoverSeedColor.kt`: new non-suspend `peek(path)`
  reads the LRU without triggering extraction. `rememberCoverSeedColor` seeds its `mutableStateOf`
  from `peek()` so a warm cover is correct on the first frame, and now animates the *target*
  color via `animateColorAsState(Motion.effectsColor)` instead of snapping — glow/dots/CTA slide
  through color space together on both the cold-arrival and hero-page-change paths.
- `ui/designsystem/HeroCarousel.kt`: the backdrop's page-change `Crossfade` switched from
  `tween(600, LinearEasing)` to `Motion.effects`. `HeroCoverThumb` joined the
  `comic-cover-$comicHash` family for `HeroPage.Tome` pages only (continue-reading); `SeriesPage`
  pages stay keyless (see Design decisions).
- `ui/library/SeriesDetailGrid.kt`: the volume `CoverCard` now passes
  `sharedElementKey = "comic-cover-${cwp.comic.comicHash}"` — completing the family the reader
  side (`ReaderScreen.kt`) already computed but nothing was actually emitting.
- Tween sweep: `PageSelector.kt`'s `AnimatedVisibility` now uses `YattaTransitions.chromeIn/Out`;
  `PageTracker.kt`'s fraction animation and `PageTrackerTrack.kt`'s four fill/card-alpha
  animations moved from local `tween(120, FastOutSlowInEasing)` to `Motion.fast`/`fastDp` (with
  `snap()` under reduced motion, replacing the `durationMillis = 0` tween); `ReaderTopBar.kt`'s
  hand-rolled `spring<IntOffset>(stiffness = 400f)` slide spec became `Motion.spatialIntOffset`.
- `docs/features/design-language/design-language-plan.md` §7: the six-rule grammar, the two
  shared-element key families, and a pointer to `YattaTransitions`/`coverSharedElement` written
  into the standing design-language doc (it had already landed, so no new `docs/motion.md`).
- Tests: `MotionTest.kt` (derived-spec stiffness/damping sharing, 5 assertions).

## Design decisions

- **`SeriesHeader` and `HeroCoverThumb` needed a structural split, not a drop-in call.**
  `coverSharedElement` appends `.clip(shape)` as the *last* modifier in its chain (so the flight
  clip and resting clip are provably the same shape). That means anything chained *before* it —
  like a `.background()` for the placeholder — ends up outside the clip and shows square corners.
  `CoverCard` was already split into an outer clipped/background Box plus an inner shared-element
  image; `SeriesHeader` and `HeroCoverThumb` were single-Box (background + sharedElement on one
  modifier) and had to be restructured to match. This is also *why* the corner-pop bug existed in
  the first place — `SeriesDetailScreenContent.kt:307`'s pre-fix code chained `.clip()` before
  `.sharedElement()` on one modifier, which never clips the overlay-rendered flight.
- **Hero `SeriesPage` pages stay keyless; only `Tome` pages join a shared-element family.** The
  library hero's `Library`/`RecentlyAdded` kinds show `HeroPage.SeriesPage`s pulled from the same
  `series` / `recentSeries` lists the grid and recently-added rail render simultaneously below —
  giving the hero's current page the same `series-cover-$id` key as a grid card risks two live
  sources for one key, which the shared-transition API leaves undefined. `HeroPage.Tome` (continue
  reading) has no such collision — the Library screen never shows an individual comic as its own
  card — so it safely joins `comic-cover-$hash`. This mirrors the plan's own reasoning for why the
  recently-added rail stays keyless.
- **Route/overlay transitions don't take a `reducedMotion` branch.** `YattaTransitions.routeEnter`
  etc. are plain fades with no scale/slide to begin with, so they're already rule 6's degraded
  form — and `NavHost`'s `enterTransition`/`exitTransition` lambdas aren't `@Composable`, so
  `LocalReducedMotion` isn't reachable there regardless. Only `chromeIn`/`chromeOut` (which do
  carry a slide) need the branch, and they're `@Composable` call sites.
- **`commitExit()` is a no-op animation for a real predictive-back gesture.** It always animates
  `exitProgress` from its *current* value to 1, rather than assuming it starts at 0. A gesture that
  already drove `exitProgress` near 1 via `seekExit` plays a negligible settle; a button/
  three-button back (which never touched `exitProgress`) plays the full recede. One code path
  covers both without the caller needing to know which triggered it.
- **`AnimatedContent` keys on `state::class`, not `state`.** Both `ReaderUiState.Loaded` and
  `LibraryUiState.Loaded` are data classes that change on every page turn / search keystroke /
  scan tick. Keying `AnimatedContent`'s `contentKey` on the state value itself (the default) would
  replay the crossfade on every such update; keying on the sealed subtype only replays it on an
  actual `Loading→Loaded`/`Loaded→Error` crossing.

## Known gaps

- **Hero first-frame Coil preload (plan §4, item 5) not implemented → #86.** The plan marked this
  "cheap, optional last" — `LibraryViewModel` preloading the first hero cover into Coil's memory
  cache when `Loaded` is built. It needs DI wiring (an injected `Context`/`ImageLoader`) that still
  doesn't exist anywhere in the codebase, which is more machinery than the item's stated weight
  justified given the skeleton + backdrop crossfade + synchronous seed already close the "arrives
  naked" gap for warm covers. Worth revisiting only if cold-start hero pop is visible on device.
- **The 7-item choreography checklist — verified on Tab S11 (2026-12-28, #91), with one sub-case
  left for a multi-item library.** Three defects caught during the pass were fixed in the same
  session and re-verified on hardware:
  - *Corner radius through flight*: **pass** on Library ↔ SeriesDetail (full-res mid-flight PNG
    captured at 5× animator scale confirms crisp rounded 8 dp corners on all four corners) and on
    SeriesDetail → Reader after fixing the `ReaderOverlay` flight below.
  - *Hole masking*: **fixed on Reader open** (`YattaNavHost`'s `ReaderOverlay` `AnimatedContent`
    now uses `.using(null)` and `Modifier.fillMaxSize()` to eliminate the `TopStart` `SizeTransform`
    crop, and `CoverOverlay` moved out of the state crossfade as a sibling backed by
    `LocalReaderOpeningKey` + `sharedElementWithCallerManagedVisibility` so the cover flies and
    melts into page 1 instead of tearing down mid-flight). `CoverOverlay` uses
    `Modifier.aspectRatio(2f / 3f)` without `fillMaxHeight()`, fitting cleanly inside both portrait
    and landscape windows without zooming past page 1. On Library ↔ SeriesDetail, no grey
    placeholder box is exposed, though symmetric `routeEnter`/`routeExit` `Motion.effects` fades
    still produce a brief midpoint double-exposure.
  - *Exit symmetry*: **pass** across all three exits after routing `ReaderGestureState.onRelease()`
    drag-dismiss commits through `commitExit()` (via `onCommitExitRequest`), eliminating the
    `SizeTransform` crop that previously fired when `onDismiss()` ran before `exitProgress` hit
    `1f`. Button-back, drag-down, and gesture predictive-back all play the same recede.
  - *Cold-start skeleton*: **pass.** `LibrarySkeleton` renders cleanly and crossfades into `Loaded`
    with no raw black gap inside hero bounds (`LibraryTopBar` sits outside the `AnimatedContent`
    and appears ~2 frames before `Loaded` begins fading).
  - *Hero colour sync*: **partial (device state).** Only one `ContinueReading` tome (`Bleach Vol.
    36`) existed on the device, so multi-page `HeroCarousel` auto-advance (backdrop + glow + dots +
    CTA moving together) could not be exercised without altering reading progress. Seed-color
    animation via `animateColorAsState(Motion.effectsColor)` *was* observed on route arrival and
    cold start.
  - *Reduced-motion collapse*: **pass** for both system `animator_duration_scale = 0` and the
    in-app toggle after two fixes: `ReaderGestureState.commitExit()` (and `springBackExit()` /
    cancel spring-back) now respects `reducedMotion`, and `rememberIsReducedMotion()` now observes
    `ANIMATOR_DURATION_SCALE` live via a `ContentObserver` instead of caching once per composition.
  - *Keyless rail fade-through*: **pass.** Tapping a Recently Added rail card runs a clean ~330 ms
    fade-through with no shared-element flight.
