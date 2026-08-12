---
type: plan
feature: motion-grounding
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/motion-grounding
---

# Motion Grounding — Plan

> One pass over every animation in the app: fix the shared-element corner pop, decide the
> "hole" question, stop the hero carousel from arriving late and naked, and replace the
> scattered ad-hoc tweens with one motion grammar. The jank is not one bug — it is four
> independent root causes plus the absence of a single system tying them together.

## Context

Four symptoms were reported, and each has an identifiable root cause in the code today.

### Symptom 1 — covers go square mid-flight (rounded → square → rounded)

`SharedTransitionLayout` renders a flying element in an **overlay** above both screens. The
overlay does **not** inherit ordinary parent modifiers — the only clip that travels with the
flight is the one passed via `clipInOverlayDuringTransition`. Nobody passes one:

- `CoverCard.kt:117` puts `.clip(artShape)` on the **parent Box**, and the
  `sharedElement()` on the image inside it (`CoverCard.kt:127`). In flight, the image is
  lifted out of that Box → unclipped → square.
- `SeriesDetailScreenContent.kt:307` chains `.clip(YattaShapes.cover)` **before**
  `.sharedElement(...)` — same outcome; the overlay redraws from the shared node down.
- The reader's `CoverOverlay` (`ReaderScreenContent.kt:334`) has **no clip at all** and uses
  `ContentScale.Fit` while every source uses `Crop` — so besides the corner pop, the image's
  framing also jumps at the moment of hand-off.

### Symptom 2 — the "hole" left at source and destination

`sharedElement` holds the layout slot (`placeHolderSize = contentSize`) but paints nothing
in it while the element is in the overlay. The slot then shows whatever is behind the image:
the `surfaceVariant` grey box (`CoverCard.kt:118`), badges, and caption — a bright grey
attention magnet on a near-black canvas.

**Is the hole good practice?** The hole itself is the *default* behavior of every
hero-element system (Compose, iOS matchedGeometry, Flutter Hero). Polished apps don't remove
it — they make it **invisible** by choreography: the destination's backdrop scrims over the
source screen within the first ~100 ms, so the eye follows the flying element and never sees
the empty slot (this is what Google Photos does). Material's container transform avoids the
hole differently — the tapped container itself morphs into the new screen — but that is a
different transition, not a fit for flying a small cover out of a grid. So: keep the
mechanism, kill the visibility. Two reasons the hole is currently so visible in Yatta:

1. **Reader open**: the reader fades in over the library with `tween(300)`
   (`YattaNavHost.kt:225`) — the library, and the hole in it, stay half-visible for the
   entire flight.
2. **Library → series detail**: no transitions are specified on the `NavHost`, so it uses
   navigation-compose's **default 700 ms cross-fade**. For 700 ms both screens are
   semi-transparent, showing **two** grey holes (source cell + destination header slot) with
   a cover flying between them. This single default is responsible for much of the
   "ungrounded" feeling.

### Symptom 3 — hero carousel arrives late, background shows through

A chain of four uncushioned arrivals, each a visible pop:

1. `LibraryUiState.Loading → Loaded` is a hard `when` cut (`LibraryScreenContent.kt:127`) —
   spinner vanishes, full grid + hero appear in one frame.
2. `HeroBackdrop`'s `AsyncImage` (`HeroBackdrop.kt:78`) has no placeholder and no
   crossfade — until Coil decodes the cover, the hero region is bare background.
3. `rememberCoverSeedColor` (`CoverSeedColor.kt:26`) starts at theme primary and snaps to
   the extracted color when the `LaunchedEffect` lands — the glow/CTA/dots all pop color,
   even when the palette is already in the `CoverPaletteCache` and could be read
   synchronously.
4. The backdrop page change uses `Crossfade(tween(600, LinearEasing))`
   (`HeroCarousel.kt:140`) — a linear fade reads mechanical next to the springs elsewhere.

### Symptom 4 — no uniformity / groundedness

`Motion.kt` was built in Phase 3 as the app's motion vocabulary — and is used by exactly
**two** files (`ReaderTopBar.kt:62`, `LibraryTopBar.kt:80`). Everything else is ad hoc:

| Site | Spec today |
|---|---|
| Nav route transitions (`YattaNavHost`) | library default: `tween(700)` cross-fade |
| Reader overlay open/close (`YattaNavHost.kt:225`) | `tween(300)` in / `tween(200)` out |
| Shared-element flight | library-default `BoundsTransform` spring, not `Motion.spatial` |
| Hero backdrop page change (`HeroCarousel.kt:140`) | `tween(600, LinearEasing)` |
| Page grid open (`PageSelector.kt:63`) | `tween(150)` |
| Tracker scrub card / fill (`PageTracker.kt:106`, `PageTrackerTrack.kt:73/83/247/257`) | local `tween`s |
| Reader cover → first page hand-off (`ReaderScreenContent.kt:76`) | hard cut on state class |
| Reader exit via back press | plain 200 ms fade — asymmetric with the shared-element entrance |

Groundedness is also broken by inconsistent *participation*: the library grid cover flies
(`series-cover-$id`), but the recently-added rail cards, the hero CTA, and
`RecentlyAddedScreen` cards don't participate at all — some taps morph, others teleport.

## Scope

**Included:**

- A written **motion grammar** (six rules, below) added to [[design-language-plan]]'s orbit
  and enforced across `ui/`.
- One shared-element helper in `designsystem/` used by every cover endpoint; corner-radius
  clip that travels with the flight; matching `ContentScale` at both ends.
- Choreography that masks the source/destination holes (fast scrim under the flight).
- Explicit `NavHost` route transitions and reader-overlay transitions built from `Motion`.
- Hero arrival: skeleton loading state, backdrop placeholder + Coil crossfade, synchronous
  palette-cache read + animated seed color, spring-based backdrop crossfade.
- Sweep of every remaining ad-hoc `tween` in `ui/` onto `Motion` tokens.
- Reader cover→first-page hand-off crossfade; reader exit recede (matches drag-dismiss).
- `Motion.kt` gains the missing typed specs (`Rect`/`IntOffset`/`IntSize` variants) so no
  call site has a reason to hand-roll a spec again.

**Excluded:**

- The ambient backdrop drift (`HeroBackdrop.kt:52`) — 8/11 s `LinearEasing` loops are
  correct for ambient motion; explicitly exempted by the grammar.
- New transition *types* (container transform, list reordering, staggered grid entrances) —
  this plan makes existing motion coherent, it does not add repertoire.
- Reader page-turn/zoom physics (pager fling, telephoto) — separate engine concern.
- `BoundaryOverpull`, drag-to-dismiss gesture *tracking* (finger-driven, not time-driven —
  already correct; only its release springs are audited).
- Predictive-back internals; `ImmersiveReaderEffect` system-bar timing.

## Approach

### §0 The motion grammar (the uniformity fix)

Six rules, written into the design language and applied by every task below:

1. **Spatial motion is a spring; only `Motion` springs.** Anything that moves or resizes
   (shared elements, slides, the reader recede) uses `Motion.spatial`. Fades and color use
   `Motion.effects`. Micro-feedback (press, scrub card) uses `Motion.fast`.
2. **No `LinearEasing` on finite animations.** Linear is reserved for infinite ambient
   loops (backdrop drift), where there is no arrival to ease into.
3. **Screens don't cross-fade slowly; elements carry the story.** Route-level fades are
   fast (effects spring, visually ~150–250 ms) and quiet; the shared element is the only
   spatial actor. A route change with no shared element is a fast fade-through, never a
   700 ms double-exposure.
4. **Every flight is clipped.** A cover in flight keeps its resting corner radius via
   `clipInOverlayDuringTransition` — shape is part of the element's identity.
5. **Nothing arrives naked.** Async content (cover bitmaps, palette colors, DB-driven
   sections) lands on a placeholder that is already the right size and roughly the right
   color, and fades/settles in — never pops into empty space.
6. **Reduced motion collapses to fast fades.** Every rule above degrades to a short fade
   when `LocalReducedMotion` is set; shared-element modifiers are skipped entirely.

`Motion.kt` grows the typed variants the APIs actually demand — `spatialRect:
FiniteAnimationSpec<Rect>` (for `BoundsTransform`), `spatialIntOffset` (slides),
`effectsIntSize` — all derived from the same two stiffness values, so tuning stays
one-file. A small `YattaTransitions` object provides the canned combinations:
`routeEnter/routeExit/routePopEnter/routePopExit`, `overlayEnter/overlayExit`,
`chromeIn/chromeOut`.

### §1 One shared-element helper (the corner-pop fix)

New `designsystem/CoverSharedElement.kt`:

```kotlin
fun Modifier.coverSharedElement(
    key: Any?,
    shape: Shape = YattaShapes.cover,
): Modifier
```

- Reads both locals; no-ops when either scope is missing **or reduced motion is on** (§0.6).
- Applies `sharedElement(..., boundsTransform = { _, _ -> Motion.spatialRect },
  clipInOverlayDuringTransition = OverlayClip(shape))` **and** the resting `.clip(shape)`
  after it, so rest state and flight state are the same shape by construction (§0.4).
- All four endpoints converge on it: `CoverCard` (passing its `artShape`, so Caption-mode
  cards fly with their true top-rounded shape), `SeriesHeader`, the reader `CoverOverlay`,
  and the hero cover thumb (new participation, below).
- `CoverOverlay` switches to `ContentScale.Crop` inside an `aspectRatio(2f/3f)` box sized
  like a cover, letterboxed on black — the flight then never changes the image's framing;
  the reader's real page replaces it at hand-off (§3). This keeps flight geometry honest
  at the cost of the overlay not previewing the full page — acceptable, it lives for
  a few hundred ms.

Corner radius during flight stays constant (8 dp). At cover-grid scale that is the resting
radius; at the reader end the element is briefly a large rounded rect against pure black,
where 8 dp is imperceptible. Animating radius with flight progress (custom `OverlayClip`
reading an animated fraction) is a follow-up knob, not needed to kill the pop.

**Participation decision:** grid cards, series header, hero cover, reader overlay
participate. The recently-added rail and `RecentlyAddedScreen` cards stay keyless *by
design* — the same series is often simultaneously visible in the rail and the grid, and two
live sources for one key is undefined behavior in the API. Keyless taps get the fast
fade-through (§0.3), which is a coherent second tier, not an accident. Document both key
families where they're defined: `series-cover-$seriesId` (grid ↔ series header),
`comic-cover-$comicHash` (volume card / hero ↔ reader).

### §2 Masking the holes (the "hole" decision)

Keep the placeholder mechanism, make it invisible (see Context for why this is the
practiced answer rather than a workaround):

- **Reader open**: split the overlay's transition — the reader's black backdrop fades in
  on `Motion.effects` (fast), while the flight runs on `Motion.spatial` (slower). The
  library and its hole are behind opaque black within the first frames of the flight.
  Implemented in `YattaNavHost`'s `AnimatedContent` via `YattaTransitions.overlayEnter` —
  no more `tween(300)` + `scaleIn`, which currently also fights the shared element (two
  spatial systems moving the same pixels).
- **Route changes (library ↔ series detail)**: explicit
  `enterTransition/exitTransition/popEnterTransition/popExitTransition` on the `NavHost`
  from `YattaTransitions.route*` — fast fade-through (outgoing drops quickly, incoming
  rises), so the two-hole double-exposure window shrinks from 700 ms to a barely-visible
  beat. This is one small change with the single largest perceived-quality payoff in the
  plan.
- **Residual softening**: `CoverCard` keeps its grey placeholder box (needed pre-Coil), but
  the shared-element image gets `placeHolderSize = animatedSize` left at default
  `contentSize` — no change — and no "ghost copy" is drawn. A dimmed ghost was considered
  and rejected: it reads as a duplicated cover the instant the flight starts, trades one
  artifact for another, and Photos-style scrim masking makes it unnecessary.

### §3 Reader open/close symmetry

- **Open**: shared-element flight + fast black scrim (§2). `CoverOverlay` hand-off to the
  first live page becomes an `AnimatedContent` on the `Loading/Loaded` state class with an
  `Motion.effects` crossfade, replacing the hard `when` cut — the cover melts into page 1.
- **Close (back press / predictive back commit)**: no return flight. The reader is showing
  page 37, not the cover; flying page 37 into a cover slot lands with a content pop, and
  reintroducing the cover just to fly it back would mean swapping the visible page for the
  cover first — worse than the disease. Instead the exit *recedes*: scale to ~0.92 +
  rounded-corner clip + fade on `Motion.spatial` — deliberately the same visual as the
  drag-to-dismiss / predictive-back gesture already produces via `exitProgress`
  (`ReaderScreenContent.kt:242`), so button-back, gesture-back, and drag-down all read as
  one exit. The library below is fully opaque during exit, so no hole shows on close.

### §4 Hero arrival (the slow-carousel fix)

Layered so each async arrival lands on a cushion (§0.5):

1. **Skeleton `Loading`**: replace the centered spinner with a structural skeleton — a
   hero-height dim block (`surfaceVariant` at low alpha) over the background plus a few
   caption-less card placeholders. `Loading → Loaded` becomes a fade-through on
   `Motion.effects`, so the page's *architecture* is stable from frame one and content
   fades into reserved space.
2. **Backdrop placeholder + crossfade**: `HeroBackdrop`'s `AsyncImage` gains a Coil
   crossfade (~200 ms) and sits on the seed-glow underlay that already exists — the seed
   color, not bare background, shows while the bitmap decodes.
3. **Synchronous seed**: add a non-suspend `CoverPaletteCache.peek(path)` and make
   `rememberCoverSeedColor` use it as the *initial* value — on every warm path (returning
   to library, hero page change) the color is correct on the first frame. The async path
   remains for cold covers, and the arrival animates via `animateColorAsState(...,
   Motion.effects)` instead of snapping — glow, dots, and CTA slide through color space
   together.
4. **Backdrop page change**: `Crossfade(tween(600, LinearEasing))` →
   `Crossfade(Motion.effects-derived spec)` (§0.2).
5. **First-frame warmth (cheap, optional last)**: `LibraryViewModel` preloads the first
   hero cover into Coil's memory cache when `Loaded` is built, so step 2's crossfade
   usually never shows at all after cold start.

### §5 The tween sweep

Mechanical, once §0's tokens exist: `PageSelector` (`tween(150)` → `chromeIn/Out`),
`PageTracker` + `PageTrackerTrack` (scrub fills/cards → `Motion.fast`, chrome fades →
`Motion.effects`), reader `AnimatedContent` (§2), `NavHost` (§2), `HeroCarousel` (§4).
`ReaderTopBar`'s reduced-motion `tween(150)` fades are *kept* — that is the sanctioned §0.6
degradation. End state: `grep tween\(` under `ui/` matches only `HeroBackdrop`'s ambient
drift, reduced-motion fallbacks, and `Motion.kt` itself.

### Sequencing

[[polish-17-utility-surfaces-plan]] restructures `SeriesDetailScreenContent` (match mode on
the grid). This plan touches the same file only in `SeriesHeader` (§1, ~10 lines), but land
**after** polish-17 to avoid a conflict on a 580-line file that is already being reworked.
No overlap with [[polish-16-phosphor-icons-plan]] or [[window-adaptivity-plan]].

## Tasks

1. **Motion tokens** — extend `Motion.kt` with `spatialRect`, `spatialIntOffset`,
   `effectsIntSize`; add `YattaTransitions` (route/overlay/chrome sets, each with a
   reduced-motion fade variant). Unit-test that the derived specs share stiffness with
   their parents. *(Build.)* ✅ *Done. Also added `effectsColor` (for the animated cover-seed
   color, Task 5) and `fastDp` (for the scrub-rail thickness animations, Task 6) — both needed
   typed variants the original list didn't anticipate, tuned from the same two stiffness
   constants as everything else. `MotionTest` covers all five derived specs.*
2. **Shared-element helper** — `designsystem/CoverSharedElement.kt` as in §1; migrate
   `CoverCard`, `SeriesHeader`, `CoverOverlay` (incl. `ContentScale.Crop` + aspect box),
   delete the four inline `with(sharedTransitionScope)` blocks. Verify corner radius holds
   through both flights. *(Build.)* ✅ *Done. `SeriesHeader`'s single-Box structure (background +
   sharedElement on the same modifier) couldn't take the helper as-is — clip must precede
   background for the placeholder to be clipped, but `coverSharedElement` clips last — so it was
   split into an outer clipped/background Box + inner shared-element image, matching `CoverCard`'s
   existing shape. Same split applied to `HeroCoverThumb` (Task 5).*
3. **Route + overlay transitions** — explicit `NavHost` transitions and the reader
   `AnimatedContent` rebuilt on `YattaTransitions` (§2, §3 open). *(Build; this is the
   biggest single feel change — verify before continuing.)* ✅ *Done.*
4. **Reader hand-off + exit** — `Loading→Loaded` crossfade inside the reader; recede-style
   exit shared between back press and the existing gesture visual (§3). *(Build.)* ✅ *Done.
   Added `ReaderGestureState.commitExit()`: animates `exitProgress` 0→1 on `Motion.spatial` then
   fires `onDismiss`. Wired to `ReaderTopBar`'s back circle and to `PredictiveBackHandler`'s
   commit path (replacing the direct `onBack()` call) — a real gesture already near
   `exitProgress = 1` makes this a no-op animation, a button/three-button back starts from 0 and
   plays the full recede, so both read as one exit.*
5. **Hero arrival** — skeleton `Loading` state, backdrop Coil crossfade, `peek` +
   `animateColorAsState` seed, spring backdrop crossfade, hero cover thumb joins the
   `comic-cover-$hash` family (§4, §1). *(Build.)* ✅ *Done, except item 5's optional Coil
   memory-cache preload — deferred, see Known gaps in the design doc. Also wired the series-detail
   volume `CoverCard` into `comic-cover-$hash` (§1 names it as part of that family but it wasn't
   actually emitting the key anywhere pre-plan) and confirmed hero `SeriesPage` pages must stay
   keyless — they duplicate a card already on screen in the grid/rail below, the same collision
   the plan calls out for the recently-added rail.*
6. **Tween sweep + grammar doc** — §5 sweep; write the six rules into
   `docs/features/design-language/` (or as `docs/motion.md` if design-language-plan hasn't
   landed); note the two key families. *(Build, ktlint, tests.)* ✅ *Done. `design-language-plan.md`
   §7 already existed and had landed, so the six rules were folded into it rather than a new file.
   Also swapped `ReaderTopBar`'s hand-rolled local `spring<IntOffset>(stiffness = 400f)` for
   `Motion.spatialIntOffset` — not in the plan's file list, but exactly the "hand-rolled spec"
   `Motion.kt`'s own doc comment says shouldn't exist anymore. `grep tween\( ui/` now matches only
   `HeroBackdrop`'s ambient drift and the two sanctioned reduced-motion fallbacks
   (`ReaderTopBar`, `YattaTransitions.chromeIn/chromeOut`).*

## Verification

- `.\gradlew.bat assembleDebug` after every task; `ktlintCheck` + `test` at the end.
- New unit tests: `Motion` derived-spec consistency; `CoverPaletteCache.peek` returns
  cached seeds synchronously and `null` cold.
- Manual choreography checklist (user, on device — no emulator in this environment):
  1. Library → series detail: cover flies **rounded the whole way**; no grey slot visible
     at either end; background screens swap in a fast quiet fade.
  2. Series detail → reader: cover flies onto black; the library/series screen is behind
     opaque black before the flight is half done; cover melts into page 1 with no framing
     jump.
  3. Reader back-press vs drag-down vs predictive-back: all three exits look like the same
     recede.
  4. Cold start: hero region shows seed-tinted skeleton, then backdrop fades in — the raw
     app background is never visible inside the hero bounds.
  5. Hero auto-advance: backdrop, glow, dots, CTA change color together, springy not
     linear.
  6. With animator scale 0 (developer options): everything degrades to instant/short
     fades; no flight, no half-drawn overlays.
  7. Rail tap (keyless): fast fade-through, no shared element — confirm it reads as
     intentional tiering, not breakage.
