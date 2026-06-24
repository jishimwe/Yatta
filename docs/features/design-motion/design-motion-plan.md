---
type: plan
feature: design-motion
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/design-motion
---

# Design Consolidation & Motion — Plan

## Context

Phases 1–2 shipped a working reader and a real library, but their surfaces are deliberately
plain: a placeholder brand palette, the default Material 3 type scale, flat cards, no cover-driven
color, no shared-element motion, and a library that is a single flat grid. The product plan
(`docs/comic-reader-android-plan.md` §6) frames Phase 3 as the moment those surfaces reach **final
fidelity** — not the first time the app looks good, but the consolidation pass.

The plan also asserts the design system is "built continuously from Phase 0." In practice only
`ui/theme/` exists, with placeholder colors (`Color.kt`), a default `Typography()` (`Type.kt`), and
no reusable component package. So a real piece of Phase 3 is **standing up `ui/designsystem/`** as
the home for tokens, motion, and shared components — the consolidation the earlier phases deferred.

**Milestone (from the product plan):**
> Side-by-side with Panels (iOS) and Mihon, ours is the best-looking *and* smoothest on a tablet.

This is a design + motion phase, not a feature phase: no new formats, no schema migration, no new
reading capabilities. It elevates what exists and adds the connective motion.

## Scope

**Included:**

- **Design-system foundation** (`ui/designsystem/`): spacing / shape / elevation tokens, a
  motion-spec token file (spring specs, wired to the stable `MotionScheme.expressive()` where
  available), and the first reusable components (`CoverCard`, `ProgressRing`, `CoverRail`,
  `SectionHeader`, `EmptyState`, a reader control surface).
- **Typography**: **Bricolage Grotesque** (a bundled OFL expressive grotesk in `res/font/`) for
  titles/display + a tuned scale on the system neutral for body/UI, wired into `YattaTypography`.
- **Brand color**: a refined light/dark brand `ColorScheme` (replacing the Phase-0 placeholders)
  while keeping dynamic color (Material You) as an option; the true-black OLED reader background
  stays. Plus a **high-contrast scheme variant** selected from the system contrast setting (see
  accessibility).
- **Cover-driven theming**: a `rememberCoverSeedColor(path)` helper (Coil + AndroidX `Palette`,
  in-memory cache) that extracts a seed at **display time** and tints the series-detail header
  gradient and reading-progress accents. No Room change (per the resolved decision below).
- **Library home rails**: a Continue-Reading rail and a Recently-Added rail above the series grid on
  the existing Library screen (Library stays the start destination — no separate Home route). Backed
  by new `ComicDao` queries (joined through `series` for the library filter) and
  `LibraryRepository`/`LibraryViewModel` state.
- **Hero cover grid**: elevate `SeriesCoverCard` to the design-system `CoverCard` (soft depth,
  reading-progress ring, refined badge), refined empty / loading / scan-progress states.
- **Motion & transitions**:
  - `SharedTransitionLayout` wrapping the `NavHost`; shared-element cover transitions
    grid → series detail (`series-cover-{seriesId}`) and series detail → reader first page
    (`comic-cover-{comicHash}`).
  - Expressive spring motion for the reader chrome overlay, reading-mode switches, and any sheets.
  - A page-turn **cross-fade** *stretch* alongside the existing slide (curl deferred — see Excluded).
  - A **real glass** reader control surface — Haze backdrop blur scoped to the chrome, with a
    translucent scrim+gradient fallback behind the same component API.
- **Accessibility & reduced-motion pass**: a `LocalReducedMotion` driven by the system animator
  duration scale that motion code consults (transitions degrade to instant/fade); a **system-driven
  high-contrast** scheme (via `UiModeManager.getContrast()`); a TalkBack content-description audit
  across the new components; large tap targets. **No in-app Settings screen this phase** — these
  preferences follow the OS rather than per-app toggles.

**Excluded (deferred):**

- **Screenshot-test harness (Roborazzi)** → **deferred to a later phase** (resolved decision 7),
  once the visual system stabilizes. The Robolectric/JUnit-5 setup friction isn't worth paying while
  the visuals churn this phase; `@Preview` + manual visual checks cover Phase 3.
- **In-app Settings screen + per-app toggles** (theme / reduced-motion / high-contrast) → deferred
  (resolved decision 8). Phase 3 drives these from system signals instead, so no `ui/settings/`,
  `PreferencesRepository`, or DataStore plumbing this phase.
- **List-detail two-pane** (`NavigableListDetailPaneScaffold`) → **Phase 4** (window adaptivity).
  Series detail stays a full-screen push route on all window sizes this phase.
- **Page-curl page-turn** → deferred (resolved decision 9). It needs a custom mesh/`RenderEffect`
  and is a perf rabbit hole; Phase 3 ships slide + (stretch) cross-fade only.
- **Collections rail content** → Phase 5 (collections don't exist yet). The rail *framework* is
  built; only the Continue-Reading and Recently-Added rails carry content now.
- **Persisted per-series color, custom covers, custom sort names** → Phase 5. Theming is
  display-time only this phase.
- **Storing a seed color in Room** → not now (resolved decision 2).

## Approach

### Why this approach

**Cover theming is computed at display time, not stored.** (Resolved decision 2 — user-selected.)
The series detail header and progress accents tint from a seed color extracted from the cover
thumbnail with AndroidX `Palette`. This keeps Room at v1 (no migration, no scan-worker change) and
keeps the palette logic entirely in the UI layer. The cost — recomputing on each visit — is bounded
two ways: covers are already-downscaled ≤256 px thumbnails (Palette over them is cheap), and a
process-level `CoverPaletteCache` (a small LRU keyed by cover path) means each cover is analyzed at
most once per process. The seam is a plain `suspend` helper plus a composable wrapper
`rememberCoverSeedColor(path)` that falls back to `MaterialTheme.colorScheme.primary` while loading
or on failure, so the UI never blocks on extraction.

**The home rails live on the Library screen, not a new Home route.** (Resolved decision 1.) Phase 2
deleted `HomeScreen` and made Library the start destination; reintroducing a separate Home would add
nav scaffolding for little gain on a single tablet surface. Instead the Library screen gains a
header region (Continue-Reading + Recently-Added `CoverRail`s) above the existing series grid. This
is one cohesive, scrollable surface. The rails need two new read paths — "in-progress comics by
`last_read_at` desc" and "comics by `added_at` desc". Because `ComicEntity` carries no `library_id`
(a comic belongs to a series, the series carries the library), both queries **join through `series`**
to filter by library, and surface through `LibraryRepository` and `LibraryUiState`. The rails are
library-wide and are **not** filtered by the search query (search narrows the grid only).

**Shared elements wrap the existing push-nav, no list-detail.** (Resolved decision 4 keeps two-pane
in Phase 4.) `SharedTransitionLayout` wraps the `NavHost`; each destination's `composable` lambda
provides the `AnimatedVisibilityScope`. We thread the `SharedTransitionScope` (via a
`CompositionLocal`) and the per-destination scope into the screens and tag the cover `AsyncImage`s
with stable keys. Two hops: grid `CoverCard` → series detail cover (`series-cover-{seriesId}`), and
series detail cover → reader first page (`comic-cover-{comicHash}`). The reader page is a telephoto
zoomable whose bounds reset as tiles load — a poor shared-element anchor — so the reader-side
transition lands on a brief **static cover image** shown on open, then cross-fades to the live zoom
surface. No new dependency — shared elements ship in the current Compose BOM.

**Motion is tokenized, driven by the stable expressive motion scheme.** `MotionScheme.expressive()`
is stable as of Material3 1.4.0 and is BOM-managed, so `MaterialTheme` can adopt it app-wide and our
`motion/` token file can expose named spatial/effects spring specs sourced from it. (The expressive
*components* remain experimental; we use only the stable motion scheme + our own tokens, so we don't
take an experimental-API dependency on the hot path.) **Verify at Layer 1** that the material3 version
resolved by Compose BOM `2026.01.01` actually exposes a stable `MotionScheme`/`MaterialTheme(motionScheme = …)`
surface; if it's still behind an opt-in there, our `Motion` token object keeps plain-spring fallbacks so
nothing on the hot path depends on the experimental annotation. All motion reads through `LocalReducedMotion`:
when the system animator scale is 0, transitions collapse to instant or a short fade — satisfying the
accessibility requirement without scattering `if` checks.

**The reader controls are real glass, scoped and with a fallback.** (Resolved decision 5 —
user-selected glass.) The reader chrome is hidden while reading and only fades in on tap, so the
blur is **off the paging hot path** — it's paid on a near-static page when controls are up, not
per-frame at 120 Hz during page turns. Min SDK 34 means Haze's blur is always the hardware
`RenderEffect` path (never a software approximation), and the blurred region is small (a top bar
strip, plus the bottom slider). We build a single `ReaderControlSurface` whose backing is swappable:
real Haze blur by default, translucent scrim+gradient as a fallback behind the *same* API. If it ever
drops frames on the Tab S11, flip the default to scrim with zero call-site changes.

**Typography bundles Bricolage Grotesque.** (Resolved decision 6.) A bundled `.ttf` in `res/font/`
(no Google-Fonts-downloadable dependency — this is an offline-first app) gives titles a characterful
expressive-grotesk identity while body/UI stay on a tuned system-neutral scale. Bundling the face
(vs. a system font) also keeps any future screenshot baselines deterministic.

**Accessibility preferences follow the OS, not an in-app Settings screen.** (Resolved decision 8.)
Reduced motion reads the system animator duration scale; high contrast reads `UiModeManager.getContrast()`
(available on our min SDK 34) and selects a high-contrast `ColorScheme` variant; dark/light follows
the system as today and dynamic color stays on. This drops the entire `ui/settings/` +
`PreferencesRepository` + DataStore plumbing this phase, keeps the phase lean, and respects the
preferences a11y users actually set at the OS level. (An explicit in-app Settings screen can land in
a later phase if per-app overrides are wanted.)

### Sub-milestones

| #  | Name | Scope |
|----|------|-------|
| 3a | Design-system foundation | `ui/designsystem/` tokens + motion specs; bundled Bricolage Grotesque + `YattaTypography`; refined brand `Color`/`Theme`; Haze dependency |
| 3b | Cover-driven theming | `CoverPaletteCache`, `rememberCoverSeedColor`; tint series-detail header + progress accents |
| 3c | Elevated grid + home rails | `CoverCard`/`ProgressRing`/`CoverRail`/`SectionHeader`/`EmptyState`; DAO + repo + VM rail queries; library header rails; refined states |
| 3d | Motion & shared elements | `SharedTransitionLayout` + cover transitions; expressive chrome/mode-switch motion; Haze glass control surface; cross-fade page turn (stretch) |
| 3e | Accessibility & docs | `LocalReducedMotion` (system scale); system-driven high-contrast; TalkBack/tap-target pass; ViewModel/cache tests; design doc |

## Tasks

### Layer 1 — Dependencies & build config (3a)

1. **Add Haze (glass control surface) to the version catalog.** New dependency
   `dev.chrisbanes.haze:haze` (`implementation`; `haze-materials` optional for prebuilt styles).
   **Pin the exact version here** against Maven Central and verify AGP 9 / Kotlin 2.2.10 / Compose
   BOM `2026.01.01` / min SDK 34 compatibility. (Min SDK 34 ⇒ Haze always uses the hardware
   `RenderEffect` blur path.) Run `assembleDebug`. Also confirm here that the BOM-resolved material3
   exposes a stable `MotionScheme` surface (see Approach).

2. **Bundle the display font (Bricolage Grotesque).** Drop the OFL `.ttf`(s) into
   `app/src/main/res/font/`, add the license file under the repo, and add a short attribution note.
   (Pure asset — no library dependency.) Run `assembleDebug`.

### Layer 2 — Data & domain (3c)

3. **Add the rail queries to `ComicDao`.** Note: `ComicEntity` has **no `library_id` column** — a comic
   belongs to a series, and the series carries `library_id`. So both queries must `JOIN series s ON
   s.id = c.series_id WHERE s.library_id = :libraryId` (mirroring `SeriesDao.getSeriesWithStatsForLibrary`),
   not a direct comic filter.
   - `getRecentlyAddedComics(libraryId, limit): Flow<List<...>>` — order by `c.added_at` desc, `LIMIT :limit`.
   - `getInProgressComics(libraryId, limit): Flow<List<...>>` — `INNER JOIN read_progress rp ON
     rp.comic_hash = c.comic_hash` (inner, not left — we only want comics with progress),
     `WHERE rp.completed = 0 AND rp.page > 0`, ordered by `rp.last_read_at` desc.
   Reuse the existing `ComicWithProgressData` projection (it already carries cover thumb, title, series
   name, page, pageCount, and the `rp_*` columns) so no extra per-item lookup and no new row type. Run
   `assembleDebug`.

4. **Surface them through `LibraryRepository`** as `getContinueReading(...)` and
   `getRecentlyAdded(...)` returning domain models (reuse/extend `ComicWithProgress`). Run `assembleDebug`.

### Layer 3 — ViewModel & palette seam (3b, 3c, 3e)

5. **Extend `LibraryUiState.Loaded`** with `continueReading: List<ComicWithProgress>` and
   `recentlyAdded: List<ComicWithProgress>`; `combine` the new flows into the existing
   `LibraryViewModel` state. The current state nests the search-filtered series flow inside
   `searchQuery.flatMapLatest { … }`; the rails are **library-wide and must not be filtered by the
   search query**, so they `combine` at the outer (per-library) level alongside the series + scan-state
   flow, not inside the search `flatMapLatest`. (`combine` takes up to 5 flows — series, scan, two
   rails fits.) Empty lists hide their rails. Run `assembleDebug`, `test`.

6. **`CoverPaletteCache` + `rememberCoverSeedColor(path)`** (in `ui/designsystem/`). The cache is a
   plain process-level LRU (`comicHash`/path → `Color`); the `suspend` extractor loads the thumbnail
   (injected Coil `ImageLoader`, or `BitmapFactory` on `Dispatchers.Default`) and runs `Palette`,
   preferring a vibrant/dominant swatch. The composable wrapper returns a seed `Color`, defaulting to
   the theme primary until ready. Cache is unit-testable independent of Compose. Run `assembleDebug`.

7. **`LocalReducedMotion`** provider (in `ui/designsystem/`): a `CompositionLocal<Boolean>` computed
   from the system animator duration scale (`Settings.Global.ANIMATOR_DURATION_SCALE == 0f`, read at
   composition; a `ContentObserver` for live changes is a nice-to-have, not required for v1). No in-app
   toggle this phase. Provided once near `YattaTheme`. Run `assembleDebug`.

### Layer 4 — UI: tokens, components, surfaces (3a–3d)

8. **Design-system tokens** (`ui/designsystem/`): `Spacing`, `Shapes`/`Elevation`, and a `Motion`
   object exposing named spring specs sourced from `MotionScheme.expressive()` (with plain-spring
   fallbacks). Adopt the motion scheme in `YattaTheme`.

9. **Typography & color**: rebuild `Type.kt` (`YattaTypography`) — display styles on the bundled
   **Bricolage Grotesque** `FontFamily`, body/label on the tuned system scale; rework `Color.kt` into
   a deliberate brand light/dark `ColorScheme` **plus a high-contrast variant**; keep `dynamicColor`
   and `ReaderBlack`. Update `Theme.kt` to pass `typography`, `motionScheme`, and to **select the
   high-contrast scheme from `UiModeManager.getContrast()`** (min SDK 34) when the system contrast is
   high.

10. **Core components** (`ui/designsystem/`): `CoverCard` (image, soft depth, `ProgressRing`
    overlay, status badge), `ProgressRing`, `CoverRail` (a titled horizontal `LazyRow` of compact
    cover items), `SectionHeader`, `EmptyState`. Each gets a `@Preview` for fast visual feedback
    during development.

11. **Elevate the library grid + add rails** (`LibraryScreenContent`): replace `SeriesCoverCard`
    with `CoverCard`; prepend a header area with the Continue-Reading and Recently-Added `CoverRail`s
    (each hidden when empty) and a `SectionHeader` over the grid; refine the scan banner, empty, and
    loading states using `EmptyState` and design-system tokens.

12. **Theme the series detail** (`SeriesDetailScreenContent`): a header that tints a gradient scrim
    behind the cover/title from `rememberCoverSeedColor(cover)`, progress accents tinted from the same
    seed; tag the cover image with the `series-cover-{seriesId}` shared key.

13. **Shared-element wiring** (`YattaNavHost` + screens): wrap `NavHost` in `SharedTransitionLayout`;
    provide `SharedTransitionScope` via a `CompositionLocal`; pass each `composable`'s
    `AnimatedVisibilityScope` into the screen; tag grid `CoverCard` covers (`series-cover-{seriesId}`)
    and the reader's first page (`comic-cover-{comicHash}`). Guard all of it behind `LocalReducedMotion`.
    - **Reader-side target:** the reader page is a telephoto `SubSamplingImage`/zoomable whose bounds
      reset as tiles load, which makes it a poor `sharedElement` anchor. Land the transition on a brief
      **static cover image** (the same `coverThumbPath`, `ContentScale.Crop`) shown over the reader on
      open, then cross-fade to the live zoom surface — rather than tagging the zoomable itself.

14. **Reader motion & control surface** (`ReaderScreenContent`): drive the chrome overlay and
    reading-mode switches with the expressive spring specs; build the top control bar (and bottom
    slider) as a **`ReaderControlSurface`** — real **Haze** backdrop blur by default with a
    scrim+gradient fallback behind the same API; add a cross-fade page-turn option to the single-page
    pager (selectable alongside slide). All motion reads `LocalReducedMotion`.
    - **File-size note:** `ReaderScreenContent.kt` is already ~512 lines — over the project's 300-line
      limit. Do **not** pile onto it; extract the control surface and per-mode pagers into their own
      files (e.g. `ReaderControlSurface.kt`, `SinglePager.kt`) as part of this task.
    - **Cross-fade is not a pager flag.** `HorizontalPager` animates as a horizontal scroll; a cross-fade
      is a custom `graphicsLayer { alpha = … }` keyed on `pagerState.currentPageOffsetFraction`, and it
      fights both the drag gesture and the telephoto zoom surface underneath each page. Treat the
      cross-fade as the **droppable stretch** of 3d — the sub-milestone's success criteria (shared
      elements + expressive chrome + glass control surface) do not depend on it. If it gets fiddly, ship
      slide-only and defer cross-fade rather than blocking the motion milestone.

### Layer 5 — Tests & docs (3e)

15. **ViewModel/unit tests**: extend `LibraryViewModelTest` for the rail state (continue-reading /
    recently-added population, empty → hidden, rails unaffected by search query); a `CoverPaletteCache`
    unit test (hit/miss, eviction); a `LocalReducedMotion`/reduced-motion behavior test where feasible.
    Run `test`.

16. **Design doc**: write `docs/features/design-motion/design-motion-design.md` (Overview, What was
    built, Design decisions, Known gaps) documenting what actually shipped.

## Dependencies

| Artifact | Wiring | Notes |
|----------|--------|-------|
| `dev.chrisbanes.haze:haze` (+ optional `:haze-materials`) | `implementation` | **NEW.** Real backdrop blur for the reader control surface; min SDK 34 ⇒ hardware `RenderEffect`. Pin + verify vs BOM `2026.01.01` / AGP 9 at Layer 1. |
| `androidx.palette:palette-ktx` | already in catalog (`1.0.0`) | Currently unused; this phase wires it up. |
| `io.coil-kt.coil3:coil-compose` | already present | Reused for palette-source thumbnail loading. |
| Material3 `MotionScheme` | Compose BOM `2026.01.01` | Motion scheme stable since material3 1.4.0; no new entry. Verify the resolved version exposes it (Layer 1). |
| Bundled display font (Bricolage Grotesque) | `res/font/*.ttf` | OFL-licensed asset, not a library. |

No Room schema change. The only new runtime dependency is Haze (the glass control surface). The
Roborazzi screenshot harness and the `org.robolectric` / JUnit-5-vintage plumbing it would have
required are **deferred** (resolved decision 7), so they are not added this phase.

## Resolved decisions

Settled with the user before/while planning; the tasks reflect them.

1. **Home rails live atop the Library screen** — Continue-Reading + Recently-Added rails above the
   series grid; Library stays the start destination. No separate Home route.
2. **Cover theming is computed at display time** — Palette over the loaded cover thumbnail, cached
   in-memory; **no** seed-color column in Room and no scan-worker change.
3. **Bundle a characterful display face** for titles + a tuned scale on the system neutral for body/UI.
4. **List-detail two-pane stays in Phase 4** — Phase 3 keeps the current full-screen push-nav.
5. **Real glass reader controls** — Haze backdrop blur scoped to the chrome (off the paging hot path),
   with a translucent scrim+gradient fallback behind one `ReaderControlSurface` API. Default to glass;
   fall back to scrim if it can't hold frame rate on the Tab S11.
6. **Display face: Bricolage Grotesque** (bundled OFL expressive grotesk).
7. **Screenshot harness (Roborazzi) deferred** to a later phase — `@Preview` + manual visual checks
   cover Phase 3; avoids the Robolectric/JUnit-5 friction during the visually-churning phase.
8. **Accessibility prefs follow the OS** — reduced motion from the system animator scale; high contrast
   from `UiModeManager.getContrast()`. No in-app reduced-motion toggle and **no Settings screen** this
   phase.
9. **Page-curl deferred** — Phase 3 ships slide + (stretch) cross-fade only.

## Verification

- `assembleDebug` succeeds after each task; `ktlintFormat`/`ktlintCheck` clean; `test` passes after
  each sub-milestone.
- Manual (3b): open a series detail — the header gradient and progress accents tint from the cover;
  a coverless series falls back to the brand primary with no flicker.
- Manual (3c): the Library screen shows Continue-Reading and Recently-Added rails populated from real
  progress/recency; both rails disappear when empty; the search box filters the grid only (rails
  unchanged); cards show progress rings.
- Manual (3d): tapping a cover runs the shared-element transition into detail, and Start/Continue runs
  it into the reader — smooth at 120 Hz with no dropped frames; mode switches and chrome use springs.
  The glass control surface holds frame rate on the Tab S11 — if it drops frames, switch the control
  surface to the scrim fallback (no call-site change).
- Manual (3e): with system "Remove animations" on, transitions degrade to instant/fade; turning on
  the system high-contrast setting visibly increases contrast; TalkBack reads every cover/rail/control;
  tap targets ≥ 48 dp.
- Milestone: place the Library, a themed series detail, and the reader side-by-side with Panels and
  Mihon — ours reads as the best-looking and smoothest on the Tab S11.
