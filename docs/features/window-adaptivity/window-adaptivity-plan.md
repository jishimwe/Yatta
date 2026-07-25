---
type: plan
feature: window-adaptivity
status: in-progress
tags:
  - type/plan
  - status/in-progress
  - feature/window-adaptivity
---

# Window Adaptivity — Plan

**Phase 4** of `docs/comic-reader-android-plan.md`. The phone/foldable population is deferred
indefinitely (we own one device), but **adaptivity is not optional**: the Galaxy Tab S11 rotates,
runs split-screen multi-window, and drives DeX on an external monitor — so the same app code must
look right across a *range of window sizes*, not just full-screen 2560×1600. This phase makes the
reader and the library survive being resized, brings the canonical large-screen list-detail pattern
to the library, and wires keyboard navigation for the Book Cover Keyboard / DeX.

The product framing is `docs/comic-reader-android-plan.md` §1a (target device — the rotation /
split-screen / DeX requirement and the "don't hardcode pixels to 2560×1600" rule), §4 Principle 3
(tablet layouts via `WindowSizeClass` + `ListDetailPaneScaffold`; spreads default in landscape),
§5 (architecture — the same adaptive stack), §7 (keyboard / volume-key navigation in the reading
spec), and §10 (the Tab S11 device matrix QA bar). The Phase 4 bullets themselves are at lines
352–356; the Phase 2 series-detail delta (line 332) explicitly punts the two-pane scaffold here.

> **Status note (2026-06-26):** Phase 3.5 (design language + immersion) is **complete** — both the
> browsing half ([[library-redesign-design]], [[hero-fullbleed-design]]) and the reader half
> ([[reader-immersion-design]], [[page-thumbnails-design]]). The main plan doc still marks 3.5
> "🔜 in progress" and Phase 4 "⬜ Next"; flipping those markers is a one-line edit that can ride
> with this work. This is the next phase.

> **Status note (2026-07-18):** Task 0 + Pillar A shipped 2026-07-15/16 and were device-verified
> 2026-07-18 — `configChanges` resize survival, window-width-driven spread ⇄ single default (replacing
> the orientation check this doc originally targeted), and reading-mode pin only on an explicit user
> pick (Room `v2 → v3`). No design doc has been written for this slice yet. Pillars C/D-remainder are
> unaffected and still apply as written.
>
> **Status note (2026-07-24):** Pillar B was refreshed against the current `activeReaderInput` overlay
> nav model — the reader is an `AnimatedContent` overlay sibling of the `NavHost` (not a route),
> `SeriesDetailScreen` already takes `seriesId` directly, and `RECENTLY_ADDED`/`SERIES(openMatch)`/`PAGES`
> reconciled.
>
> **Status note (2026-07-25) — Pillar B (list-detail scaffold) is REJECTED.** It was built
> (`LibraryPaneScaffold` on `NavigableListDetailPaneScaffold`, commit `18b4135`), device-tested on the
> Tab S11, and **reverted** the same day (`ea79a33`). `ListDetailPaneScaffold` gives the list pane a
> fixed ~360 dp rail and assumes it's a *list-shaped* thing; the library home is a full editorial layout
> (hero + "Recently added" rail + adaptive grid), so it was guillotined into a narrow column while the
> detail pane sat empty until a tap — a pattern mismatch, not a tunable breakpoint. **Decision: no
> two-pane for the library.** Series detail stays a pushed route; wide / DeX windows are filled by the
> already-adaptive grid columns + a larger hero + Pillar D's max-content-width cap. See §Pillar B and
> D4 below. Pillars C / D-remainder are unaffected.

## Context

Adaptivity is *partly* there already, and the gaps are specific:

1. **The reader collapses spreads on the wrong signal.** `ReaderScreenContent.LoadedReader` reads
   `LocalConfiguration.current.orientation == ORIENTATION_LANDSCAPE` and a `LaunchedEffect(isLandscape)`
   force-switches `Single` ⇄ `Spread` (`ReaderScreenContent.kt:156-165`). **Device orientation is not
   window width.** In a 50/50 split-screen on a landscape-held tablet each window is portrait-shaped
   and *narrow*, yet the device orientation is still landscape — so the reader would force a two-page
   spread into a window too narrow to read it. DeX free-form windows have the same problem. The §1a
   rule is explicit: *"The reader must survive being resized (don't assume full-screen); spreads
   collapse to a single page in narrow windows."* The trigger must be the **window's** width, not the
   device's orientation.

2. **The auto-switch stomps the user's choice — including a *persisted* one.** That same
   `LaunchedEffect` blindly overrides the reading mode on every orientation flip. A reader who
   deliberately picked single-page in landscape has it yanked back to spread. There's no notion of
   "the user pinned this mode," so any window-driven default fights manual selection. Critically,
   reading mode is **already persisted per-comic**: `open()` seeds `readingMode` from
   `ComicSettingsStore` (`ReaderViewModel.kt:166-175`) and `setReadingMode` writes back on every call
   (`ReaderViewModel.kt:304-309`). So a window-driven default must reconcile with **two** prior
   choices — an in-session pin *and* a saved per-comic mode — and an automatic flip must not clobber
   the saved value. (Per-*series* mode persistence is still Phase 5; per-*comic* already exists and
   this phase must not regress it.)

3. **Series detail is a pushed route, not a two-pane.** `YattaNavHost` has separate `library` and
   `library/series/{seriesId}` destinations; tapping a series *pushes* the detail screen and back
   pops it (`YattaNavHost.kt:62-105`). On an expanded tablet window this wastes the width that §4
   Principle 3 / §5 call to fill with a `ListDetailPaneScaffold` (library list pane + series detail
   pane, side-by-side). Phase 2's design doc flagged this exact conversion as Phase 4 work
   ([[library-design]]; plan line 332). **(→ attempted and rejected 2026-07-25 — the scaffold crams
   the editorial library into a narrow column; see §Pillar B / D4. The pushed route stays; wide
   windows are filled by the grid/hero/max-width instead.)**

4. **No keyboard or volume-key navigation.** Grepping the source finds zero `onKeyEvent` /
   `onPreviewKeyEvent` / volume-keycode handling. §7 lists *"volume-key paging, keyboard shortcuts
   (DeX / Book Cover Keyboard)"* and the Phase 4 bullet calls to *"wire up keyboard shortcuts for
   paging and navigation."* On DeX and with the Book Cover Keyboard the reader should page with the
   arrow keys without reaching for the screen.

5. **The activity recreates on every resize.** `MainActivity` calls `enableEdgeToEdge()` only
   (`MainActivity.kt:13-21`) and the manifest declares **no** `android:configChanges`
   (`AndroidManifest.xml:43-51`). So every rotation, split-screen enter/exit, and DeX drag-resize
   *recreates* the activity. For a pure-Compose single-activity app that means a teardown/rebuild
   flash mid-read on every resize tick — exactly what a smooth DeX window-drag must not do. The
   reader-immersion verification deliberately deferred "survives the configuration change" tuning to
   this phase ([[reader-immersion-plan]] Verification item 7).

What's already correct and should be **reused, not rebuilt**: `LibraryGrid` columns are already
width-derived — `GridCells.Adaptive(minSize = CoverCardMinWidth)` (`LibraryScreenContent.kt:369`,
via the Cover Layout Revisit), so they scale with window width for free; `HeroCarousel` has an
`isExpanded` flag; the three `androidx.compose.material3.adaptive` artifacts — `adaptive`,
`adaptive-layout`, **`adaptive-navigation`** — are already on the classpath
(`app/build.gradle.kts:120-122`, catalog `material3Adaptive = "1.2.0"`), so `ListDetailPaneScaffold`
and `rememberListDetailPaneScaffoldNavigator` are available with **no dependency change**. The
reader's seek plumbing (`leadPageForSlot` / `slotIndexForPage`, the `PageSelector` `onSeekTo`, the
`ImmersiveReaderEffect`) all landed in Phase 3.5 and is exactly what keyboard paging and the
spread-recalibration hook into.

This phase touches **navigation structure** (the list-detail conversion) and a **manifest config
contract** (`configChanges`) — both are the kind of decision [[process]] says to surface explicitly,
because they shape later features (Phase 5 metadata-editor pane, Phase 7 connectivity panes). They're
called out in Decisions and Open questions below.

## Scope

**Included:**

- **Window-aware reader.** Drive the `Single` ⇄ `Spread` default from the **window width size class**
  (`EXPANDED` ⇒ spread, `MEDIUM`/`COMPACT` ⇒ single), not device orientation. The reader survives a
  live resize: switching width buckets mid-read preserves the current **content page** across the
  spread↔single transition (reusing the `leadPageForSlot` / `slotIndexForPage` calibration helpers).
- **Respect manual mode.** A "user-pinned reading mode" flag so an explicit selection from the reader
  chrome is **not** stomped by the window-driven default. Pin lasts for the open comic; closing/opening
  resets to the window default. (Per-series mode persistence stays Phase 5 settings.)
- **List-detail library/series — ❌ REJECTED 2026-07-25 (built, device-tested, reverted).** The plan
  was to convert the `library` + `library/series` destinations into one `ListDetailPaneScaffold` host
  (library grid = list pane, series detail = detail pane, side-by-side in `EXPANDED`). On device this
  crammed the editorial library (hero + rails + adaptive grid) into a ~360 dp column with a dead empty
  detail pane — `ListDetailPaneScaffold` assumes a list-shaped list pane, which the library home isn't.
  **Dropped:** series detail stays a pushed route; wide windows are filled by the adaptive grid + hero
  + Pillar D max-content-width instead. See §Pillar B / D4 for the full autopsy.
- **Keyboard navigation (DeX / Book Cover Keyboard).** Reader paging via the standard keys —
  arrows, space, Page Up/Down, Home/End — RTL-aware (reading-forward key = "next"), mapped onto the
  existing seek/scroll plumbing; webtoon/continuous scroll with up/down; Esc/Back exits. Best-effort
  library grid focus traversal + Enter-to-open for the cover grid.
- **Resize survival.** Add `android:configChanges` to `MainActivity` so Compose relayouts from
  `LocalConfiguration` recomposition without an activity recreate — smooth DeX drag-resize, no reader
  reload flash, pager/telephoto/immersive state preserved. Re-assert immersive bars after a
  multi-window enter/exit (no leaked visible bars).
- **Very-wide / external-monitor tuning.** Derive library grid columns from available width (not a
  fixed cap of 5) so a DeX external monitor uses the space (≈6–8 columns); keep hero/editorial
  surfaces from stretching awkwardly ultra-wide (sane max content width / centering).
- **Tests.** Pure unit tests for the window-class → reading-mode + pin-override decision and the
  content-page-preserving spread↔single mapping; reader VM state test for the pin flag; where
  unit-testable, the keyboard key→event mapping.

**Excluded (deferred, with rationale):**

- **Compact-phone single-pane layouts and foldable hinge handling.** Explicitly deferred by the plan
  (Phase 4 bullet: *"not built unless the app ever targets those devices"*). The size-class structure
  this phase lays down means adding them later is cheap — we keep the `COMPACT` branch behaving
  sensibly (single-pane, single-page) but do **not** chase phone-specific polish or `HingeInfo`
  two-pane-around-the-fold layouts on hardware we don't own.
- **Volume-key paging.** §7 mentions it, but reliable volume-key capture needs an Activity-level
  keycode intercept (`onKeyDown`/`dispatchKeyEvent`) outside Compose's key pipeline, and it conflicts
  with media volume in other contexts. Keep Phase 4 within the Compose key path; volume paging can
  return as an opt-in Phase 5 reader setting (see Open questions).
- **Multi-instance / multiple app windows** (two reader windows side-by-side from the same app) and
  drag-and-drop import. Niche; not required by the §10 matrix.
- **S Pen, page filters, metadata editor** — Phase 5, untouched here.
- **DeX-specific desktop chrome** (menu bars, right-click context menus). Out of scope; standard
  adaptive layout + keyboard is the bar.

## Approach

Four pillars (A–D), each built and verified in compilable layers per [[process]] (model → VM → UI →
tests; `assembleDebug` after each). **No new dependency** — see Dependencies. The one exception to the
A→B→C→D order: the `android:configChanges` manifest one-liner (part of Pillar D) is **pulled forward
to land first** (Task 0), because without it every resize *recreates the activity* and Pillar A's
live-resize verification ("resize mid-read holds the page and the right mode") can't actually be
observed. After that, Pillar A is the smallest, highest-payoff fix and lands first; B is the largest
(navigation) and is sequenced after A so the reader is already correct when the scaffold reshapes how
it's reached.

### Pillar A — Window-aware reader (spread ⇄ single by window width)

- Replace the device-orientation trigger in `ReaderScreenContent.LoadedReader`
  (`ReaderScreenContent.kt:156-165`) with a **window-width** read:
  `currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass == EXPANDED` ⇒ the
  *responsive default* is `Spread`, otherwise `Single`. (`EXPANDED` ≈ ≥840 dp wide — the M3 breakpoint
  at which two pages are actually readable.) Webtoon / continuous-horizontal are left alone, as today.
- **A pure decision function** `resolveReadingMode(width: WindowWidthSizeClass, current: ReadingMode,
  userPinned: Boolean): ReadingMode` (in `domain/` or alongside the reader): returns `current` when
  `userPinned` or when `current` is a continuous mode; otherwise maps width → `Spread`/`Single`. Pure
  ⇒ unit-tested (expanded/medium/compact × pinned/unpinned × each starting mode).
- **Pin flag + persisted-mode reconciliation (D2 / D2a).** Add `readingModeUserPinned: Boolean` to
  `ReaderUiState.Loaded` (default `false`). The reconciliation has three rules:
  - **Manual** `ReaderEvent.SetReadingMode` from the chrome sets the pin `true` **and** persists (the
    existing `setReadingMode` path, unchanged).
  - **(Re)open** resets the pin to `false` *unless a mode was persisted for this comic* — a saved
    `readingMode` is a prior explicit choice, so `open()` sets `readingModeUserPinned = true` when
    `settingsStore.load(comicId)` returned a mode, so the window default never silently overrides it.
    A comic with **no** saved mode opens unpinned and takes the window default. This applies to the
    Phase 3.5 in-place `OpenAdjacent` re-open too, which already routes through `open()`.
  - **Automatic** switches: the resize `LaunchedEffect` calls `resolveReadingMode(...)` and emits
    `SetReadingMode(auto = true)` only when the result differs **and** the user hasn't pinned. The
    `auto = true` path neither sets the pin nor **persists** — so a transient window-driven flip never
    pollutes the per-comic `ComicSettingsStore` value. (Add the `auto` flag to `ReaderEvent.SetReadingMode`,
    default `false`; `setReadingMode(mode, auto)` skips `persistSettings()` and the pin-set when `auto`.)
- **Content-page preservation across the switch.** When width flips spread↔single mid-read, the page
  index space changes (slot index vs content page). Convert through the existing helpers so the reader
  stays on the same content page: single→spread uses `slotIndexForPage(currentContentPage)`,
  spread→single uses `leadPageForSlot(currentSlot)` (both already exist and are covered by
  `SpreadLayoutTest` from [[reader-immersion-design]]). No new layout math.

### Pillar B — List-detail library/series — ❌ REJECTED 2026-07-25

> **❌ REJECTED 2026-07-25.** Built (`LibraryPaneScaffold`, commit `18b4135`), device-tested on the Tab
> S11, reverted the same day (`ea79a33`). **Why:** `ListDetailPaneScaffold` gives the list pane a fixed
> ~360 dp rail and hands the rest to the detail pane — it assumes the list pane is a genuinely
> list-shaped thing (an inbox, a settings list). The library home is *not* a list: it's a hero cover +
> "Recently added" rail + an adaptive N-column series grid. The scaffold crammed all of that into one
> narrow column and left the detail pane a dead empty two-thirds until a series was tapped. That's a
> pattern mismatch, not a breakpoint you can tune. **Superseding decision (D4):** the library keeps
> series detail as a **pushed route** (as it is today); wide / split-screen / DeX windows are filled by
> the already-adaptive grid columns (`GridCells.Adaptive`), a larger hero, and the max-content-width cap
> tracked in Pillar D — not by a second pane.
>
> The design below is **kept as a record of what was tried** so nobody re-attempts the naive "library
> grid = list pane" scaffold. Its `activeReaderInput` overlay nav-model description is still accurate
> and useful for Pillars C/D.

> **Refreshed 2026-07-24** against the current `activeReaderInput` overlay nav model. The original
> draft assumed the reader was a `NavHost` route and that only `library` + `library/series`
> destinations existed; both are now false. The *intent* is unchanged — fill an expanded window with
> the library grid and series detail side by side — but the mechanics and the shared-element risk are
> re-derived below.

**Current nav model (`YattaNavHost.kt`), for reference:**
- One top-level `SharedTransitionLayout` provides `LocalSharedTransitionScope`; inside it a
  `GlassModalHost` wraps the `NavHost`.
- `NavHost` destinations, each providing its own `LocalAnimatedVisibilityScope`: `LIBRARY`
  (`LibraryScreen`), `RECENTLY_ADDED` (`RecentlyAddedScreen`), `SERIES` =
  `library/series/{seriesId}?openMatch={openMatch}` (`SeriesDetailScreen`), `PAGES` =
  `library/series/{seriesId}/pages/{comicId}` (`SeriesPageGridScreen`).
- **The reader is not a route.** It's an `AnimatedContent(targetState = activeReaderInput)` overlay
  that is a *sibling of the `NavHost`*, drawn above the still-composed browse screen; opening a comic
  sets `activeReaderInput`, `onBack` sets it to `null`. It provides its own `LocalAnimatedVisibilityScope`
  (the `AnimatedContent` scope).
- `SeriesDetailScreen(seriesId: Long, startWithMatch: Boolean = false, …)` **already takes `seriesId`
  as a direct parameter** (its own KDoc says so) — the old Task 4 "parameterize by id" is already
  satisfied; no `SavedStateHandle` refactor remains.

**Shape of the change:**

- Introduce a `LibraryPaneScaffold` host composable at the **`LIBRARY`** destination, wrapping
  `NavigableListDetailPaneScaffold` + `rememberListDetailPaneScaffoldNavigator<Long>()` (the selected
  `seriesId` as the detail content key):
  - **List pane** = the existing `LibraryScreen` (hero + editorial grid) — unchanged internally; its
    `onSeriesTap(seriesId)` becomes `navigator.navigateTo(Detail, seriesId)` instead of a NavHost
    `navigate`. `onComicTap` is **untouched** — it still sets `activeReaderInput` (the reader overlay
    is orthogonal to the scaffold).
  - **Detail pane** = the existing `SeriesDetailScreen(seriesId = …)` keyed off
    `navigator.currentDestination?.contentKey` (a nullable `Long`). Its `onComicTap` still sets
    `activeReaderInput`; `onBack` → `navigator.navigateBack()`. **`contentKey` is null until a series
    is tapped**, so in `EXPANDED` — where both panes are always visible, including on first open — the
    detail pane needs an explicit **empty/placeholder state** ("no series selected"). Today series
    detail is only ever reached by a tap, so this empty state is **net-new UI** this pillar must add
    (and it's what MEDIUM/COMPACT never shows, since there the detail pane only appears after a
    `navigateTo`).
  - In `EXPANDED` the scaffold shows both panes; in `MEDIUM`/`COMPACT` it shows one at a time and
    `navigator.navigateBack()` returns from detail to list — matching today's push/pop feel.
- **The reader stays the `activeReaderInput` overlay, not a pane** (D5, restated for the overlay
  model). A comic tap from the list pane, the detail pane, `RecentlyAddedScreen`, or
  `SeriesPageGridScreen` all set `activeReaderInput`; the overlay renders full-screen above the whole
  scaffold. The reader is true-fullscreen immersive (Phase 3.5) and must own the whole window. (No
  three-pane / reader pane.)
- **The three destinations the old draft omitted, reconciled:**
  - **`SERIES` route stays** — as a full-screen destination layered above the scaffold — because
    `RECENTLY_ADDED`'s `onSeriesTap` and the library's `onFindMetadata(openMatch = true)` deep-link
    into it. Series detail thus has two surfaces that both call the same `SeriesDetailScreen(seriesId)`
    composable: the scaffold detail pane (from the library grid) and the standalone route (from
    recently-added and the match deep-link). Minimal duplication — one composable, two call sites.
  - **`PAGES`** (page grid) stays a full-screen route on top of the scaffold, reached from the detail
    pane's `onComicGridTap` exactly as today; its `onNavigateToReader` sets `activeReaderInput` (with
    `startPage`).
  - **`RECENTLY_ADDED`** stays a full-screen route; its `onSeriesTap` continues to
    `navController.navigate(Routes.series(id))` (the preserved `SERIES` route), not the scaffold
    navigator — a cross-destination hand-off into the scaffold's selection isn't worth it.
- **Back-stack & predictive back.** `NavigableListDetailPaneScaffold` bridges the scaffold navigator
  into the system back gesture at the `LIBRARY` destination (detail→list, predictive-back animated)
  before back falls through to the `NavHost`. The reader overlay keeps its own back (sets
  `activeReaderInput = null`); the full-screen `SERIES`/`PAGES`/`RECENTLY_ADDED` routes keep
  `popBackStack()`.
- **Shared-element risk (re-derived for the overlay model).** The old draft's central fear — that
  merging `library` and `library/series` into one scaffold destination collapses two per-destination
  `AnimatedVisibilityScope`s and breaks the cover→reader bounds — is **largely moot now**, because the
  reader is an overlay *sibling* of the `NavHost`, not a child destination: the hand-off is always
  `<browse-destination scope> → <reader-overlay scope>` under the one top-level `SharedTransitionLayout`,
  regardless of which pane the cover sat in. It already works from `library`, `series`, and `pages`
  today. The genuinely new risk is narrower — whether `ListDetailPaneScaffold`'s internal pane
  **animation/clipping** distorts the shared-element *source* bounds when the tapped cover lives in the
  detail pane. Because the reader overlay opens **above a still-composed scaffold**, the source stays
  measurable for the return flight — a better position than the old route model, where navigating could
  dispose the source. **Validate the detail-pane cover → reader flight first.** Fallback if the pane
  clips or offsets the bounds: render the two-pane only in `EXPANDED` and route to the standalone
  `SERIES` destination for the detail in `MEDIUM`/`COMPACT` (the "hybrid" — now nearly free, since the
  `SERIES` route is retained for recently-added / deep-link anyway).

### Pillar C — Keyboard navigation (DeX / Book Cover Keyboard)

**Tight brief — this is a mechanical, testable feature; no design ceremony.**

**Core (pure, unit-tested).** `keyToReaderAction(key: Key, type: KeyEventType, direction: ReadingDirection): ReaderKeyAction?`
in `ui/reader/`. Returns an **intent**, not a page number — `Next` · `Previous` · `First` · `Last` ·
`ScrollForward` · `ScrollBackward` · `Exit`. Only acts on `KeyEventType.KeyDown`; RTL swaps the arrow
keys so the reading-forward key is always `Next` (same rule the over-pull uses). Map:
- `Next` ← DirectionRight, PageDown, Spacebar (LTR; Right/Left swap under RTL)
- `Previous` ← DirectionLeft, PageUp (LTR; swap under RTL)
- `First` / `Last` ← Home / End
- `ScrollForward` / `ScrollBackward` ← DirectionDown / DirectionUp
- `Exit` ← Escape

Unit tests: each key, both directions, the RTL swap, unmapped key → `null`. This is the whole
plannable core — the rest is wiring.

**Wiring — the one thing the code doesn't hand you.** There is **no hoisted seek** at `LoadedReader`.
Each pager (`SinglePager` / `SpreadPager` / `WebtoonReader` / `ContinuousHorizontalReader`) owns its own
`pagerState` / `lazyListState` and wires `PageSelector.onSeekTo` **locally**. So the key handler must
live *inside each pager* (where the state is), not on the outer `LoadedReader` `Box`. Per pager: add
`Modifier.focusRequester(...).focusable().onPreviewKeyEvent { … }`, request focus on load, run the event
through `keyToReaderAction`, and apply the intent to that pager's own state using the same call its
`PageSelector` already uses:
- paged (Single/Spread): `Next`/`Previous` → `pagerState.scrollToPage(current ± 1)`; `First`/`Last` →
  page 0 / last; `ScrollForward/Backward` behave as Next/Previous.
- webtoon/continuous: `ScrollForward`/`Next` → advance ~one viewport (`lazyListState.animateScrollBy`);
  `First`/`Last` → `scrollToItem`.
- `Exit` → `gestureState.commitExit()` (the same recede as button/gesture back).

Optional: extract a `Modifier.readerKeyboard(direction, readingMode, onAction)` if the per-pager
repetition grates. Not required.

**Library grid (best-effort, separate).** Cover cards `.focusable()` so a keyboard can arrow the
`LazyVerticalGrid` and Enter opens the focused item. Mostly falls out of Compose focus traversal; scope
is "works with a keyboard," not a bespoke focus design. Drop it if it fights the existing click handling.

**Device-only unknown.** Whether DeX / the Book Cover Keyboard actually deliver these `KeyEvent`s to the
focused Compose node — the mapper is unit-proven, but the wiring needs a real keyboard on the Tab S11.

### Pillar D — Resize survival + wide-window tuning

- **`android:configChanges` on `MainActivity`** (`AndroidManifest.xml:43-51`): **sequenced first as
  Task 0** (see Tasks) so Pillar A's live-resize verification is observable — listed here with Pillar D
  for topical grouping, but built before Pillar A.
  Value: `screenSize|smallestScreenSize|screenLayout|orientation|keyboardHidden|keyboard|density|uiMode`.
  In a pure-Compose single-activity app this is the recommended path: the activity is **not** recreated
  on resize; Compose recomposes from the updated `LocalConfiguration` / `currentWindowAdaptiveInfo`,
  so DeX drag-resize is smooth and the reader keeps its pager/telephoto/immersive state with no reload
  flash. We use no `-land` / `-sw*` resource qualifiers (everything is Compose dp logic), so nothing
  depends on recreation. (Alternative — default recreate + `rememberSaveable` — rejected for the
  drag-resize flash; see Decisions.)
- **Re-assert immersion on window change.** `ImmersiveReaderEffect` (Phase 3.5) keys off
  `chromeVisible`; ensure it also re-applies hide/show when the window/insets controller changes after
  a multi-window enter/exit, so no system bar leaks visible after a resize. (Keying the
  `DisposableEffect`/`LaunchedEffect` on the view/window identity covers this.)
- **Wide-window columns — already shipped.** `LibraryGrid` (and the series-detail / recently-added
  grids) already derive their column count from width via `GridCells.Adaptive(minSize = CoverCardMinWidth)`
  (`LibraryScreenContent.kt:369`, Cover Layout Revisit), so an external DeX monitor already gains
  columns as the window widens.
- **Max content width — not planned; build-and-eyeball.** Ultra-wide (DeX external monitor) can stretch
  the hero + single-column editorial rails. The fix is a `widthIn(max = …)` / centering cap, but the
  *number* is a taste call no doc can set — add a cap, look at it on the tablet, nudge it. **No spec
  here on purpose:** the Pillar B episode proved that desk-planning a look-and-feel bet just burns
  effort a five-second glance at the running app would settle. (`Adaptive` grid stays unbounded — only
  the hero and editorial surfaces over-stretch.)

### Data / control-flow summary

```
currentWindowAdaptiveInfo().windowWidthSizeClass ─┐
ReaderUiState.Loaded.readingModeUserPinned ───────┼─▶ resolveReadingMode(width, current, pinned)  (pure, Pillar A)
ReaderUiState.Loaded.readingMode ─────────────────┘        └─▶ SetReadingMode(auto) only if differs & !pinned
                                                           (content page preserved via leadPageForSlot/slotIndexForPage)

[Pillar B — ❌ REJECTED 2026-07-25, see §Pillar B. Kept as a record of what was tried:]
LibraryPaneScaffold @ LIBRARY (NavigableListDetailPaneScaffold + navigator<Long>)   (Pillar B)
   ├─ List pane:   LibraryScreen         → onSeriesTap = navigator.navigateTo(Detail, seriesId)
   ├─ Detail pane: SeriesDetailScreen(seriesId = navigator.contentKey)
   └─ comic tap (list / detail / pages / recently-added) → activeReaderInput = …
                                          (reader = AnimatedContent overlay sibling of NavHost, NOT a route)
RECENTLY_ADDED · SERIES(openMatch) · PAGES stay full-screen NavHost routes above the scaffold

onPreviewKeyEvent → keyToReaderAction(key,type,dir) → onSeekTo / scrollToPage / scrollToItem  (Pillar C)

AndroidManifest configChanges → no recreate → LocalConfiguration recomposition → relayout  (Pillar D)
```

## Decisions

Made up front so the build doesn't stall; each row records the rejected alternative. Locked unless
flagged in Open questions.

| # | Decision | Chosen | Alternative(s) rejected | Why |
|---|---|---|---|---|
| D1 | Spread ⇄ single trigger | **Window width size class** (`EXPANDED` ⇒ spread) | Device orientation (`LocalConfiguration.orientation`) — the current code | Split-screen/DeX give narrow windows on a landscape device; §1a says spreads collapse in narrow *windows*, never assume full-screen. |
| D2 | Manual mode override | `readingModeUserPinned` flag; window default applies only when unpinned; resets per (re)open | Keep blind override; persist mode per-comic/series now | Respect the user's explicit choice; per-series persistence is Phase 5 settings, not adaptivity. |
| D2a | Saved per-comic mode vs window default | On (re)open a **persisted** `readingMode` counts as pinned (window default never overrides it); `SetReadingMode(auto = true)` neither sets the pin **nor persists** | Let the window default override the saved mode on open; persist auto-switches like manual ones | A persisted mode is a prior explicit choice (D2's own rationale); auto-switches must not pollute the per-comic `ComicSettingsStore` (`ReaderViewModel.kt:166-175`, `:304-309`). |
| D3 | Content page across resize | Preserve **content page**, convert slot↔page via existing `leadPageForSlot`/`slotIndexForPage` | Reset to page 0; preserve raw pager index | Resizing must not lose the reader's place; the helpers already exist and are tested. |
| D4 | Library/series large-screen layout | ~~`ListDetailPaneScaffold` host~~ → **REVERSED 2026-07-25: no library two-pane; series detail stays a pushed route** | The scaffold (built + reverted); hand-rolled `BoxWithConstraints` two-pane | On device the scaffold crammed the editorial library (hero + rails + adaptive grid) into a ~360 dp list-pane column with a dead empty detail pane — `ListDetailPaneScaffold` assumes a *list-shaped* list pane, which this home screen isn't. Wide windows filled by adaptive grid + hero + max-width (Pillar D) instead. |
| D5 | Reader placement | Reader stays the **`activeReaderInput` `AnimatedContent` overlay** above the scaffold (it's no longer a route) | Make the reader a third/extra pane; revert it to a NavHost route | Reader is true-fullscreen immersive (Phase 3.5) and must own the whole window; the overlay already sits above the still-composed browse screen. |
| D6 | Shared-element wiring | **MOOT (D4 reversed 2026-07-25 — no detail pane).** ~~Hand-off is `<scaffold destination scope> → <reader-overlay scope>`; verify the detail-pane cover's bounds survive pane clipping~~ | — | With no library two-pane there is no detail-pane cover to hand off; the cover→reader flight is unchanged from today's single-pane behaviour. |
| D7 | Keyboard mechanism | Compose `onPreviewKeyEvent` + `FocusRequester` in the reader; pure `keyToReaderAction` mapper | Activity `dispatchKeyEvent` | Compose-local, testable, no Activity coupling; standard keys cover DeX + Book Cover Keyboard. |
| D8 | Volume-key paging | **Deferred** (opt-in Phase 5 setting) | Include now | Needs an Activity keycode intercept outside Compose and conflicts with media volume; keep Phase 4 in the Compose key path. |
| D9 | Config-change handling | Add `android:configChanges` to `MainActivity` (no recreate; Compose relayouts); **sequenced first (Task 0)** | Default recreate + `rememberSaveable`; leave it in Pillar D order | Smooth DeX drag-resize, no reader reload flash, preserves pager/telephoto/immersive state; we use no resource qualifiers that need recreation. Landing it first makes Pillar A's live-resize behaviour observable. |
| D10 | Wide / external-monitor columns | Width-derived column count (adaptive min-cell or width buckets) + max content width | Keep fixed `EXPANDED -> 5` | External DeX monitor wastes width at 5; ultra-wide must not stretch the hero. |
| D11 | Phone / foldable | **Excluded** (keep sane single-pane/single-page `COMPACT` branch only) | Build phone polish + hinge layouts now | Plan defers them; the size-class structure makes adding them cheap later on hardware we'd actually own. |
| D12 | New dependencies | **None** | Add a window/keyboard helper lib | `material3-adaptive` (incl. `adaptive-navigation`), `WindowSizeClass`, and Compose key/focus APIs are all already present. |

## Tasks

Compilable layers; `assembleDebug` after each, `ktlintCheck` + `test` clean at each pillar boundary,
per [[process]]. Task 0 (the `configChanges` one-liner) lands first so live resize is observable; then
A (smallest, highest payoff), then B (largest — navigation), then C, then D + quality.

> **Progress (2026-07-15, updated 2026-07-24):** **Phase 4-0 and Phase 4-A are implemented** (Tasks
> 0–3) — code + unit tests green (`assembleDebug` / `testDebugUnitTest` / `ktlintCheck` clean);
> device-verified 2026-07-18. Pillars B/C/D not started. **Pillar B has since been refreshed
> (2026-07-24)** for the current nav model — the reader is an `AnimatedContent` overlay driven by
> `activeReaderInput` (not a NavHost route), and `RECENTLY_ADDED` / `SERIES(openMatch)` / `PAGES` are
> now reconciled in the rewritten section. **Pillar D's** wide-column task is **already shipped** (grid
> is `GridCells.Adaptive(minSize = CoverCardMinWidth)` everywhere via the Cover Layout Revisit) — only
> max-content-width polish + re-assert-immersion remain.

**Phase 4-0 — Resize-survival foundation (lands first)** ✅ *done 2026-07-15*
0. Add `android:configChanges=screenSize|smallestScreenSize|screenLayout|orientation|keyboardHidden|keyboard|density|uiMode`
   to the `MainActivity` block (`AndroidManifest.xml:43-51`). Pure-Compose single-activity ⇒ no
   recreate on resize; Compose relayouts from the updated `LocalConfiguration` / `currentWindowAdaptiveInfo`.
   Without this, every resize recreates the activity and the Pillar A live-resize checks below can't be
   observed. `assembleDebug`. Manual: rotate / split-screen — no recreate flash. (The
   `ImmersiveReaderEffect` re-assert and wide-window tuning stay in Task 9.)

**Phase 4-A — Window-aware reader** ✅ *done 2026-07-15 (on-device verify pending)*
1. Pure `resolveReadingMode(width, current, userPinned)` + unit tests (expanded/medium/compact ×
   pinned/unpinned × Single/Spread/continuous). `assembleDebug`.
2. `ReaderUiState.Loaded.readingModeUserPinned` (default false) + `auto` flag on
   `ReaderEvent.SetReadingMode` (default false). Manual `SetReadingMode` sets the pin and persists;
   `auto = true` does neither. `open()` sets the pin `true` when `settingsStore.load` returned a saved
   mode, else resets it to `false` (incl. `OpenAdjacent`). VM state test (Turbine/MockK): manual sets
   pin + persists; a saved-mode open is pinned so a window-default pass no-ops; an unsaved-mode open
   takes the default; `auto` switch doesn't persist.
3. Swap `ReaderScreenContent.LoadedReader` from `LocalConfiguration.orientation` to
   `currentWindowAdaptiveInfo()` width; call `resolveReadingMode`; preserve content page via
   `leadPageForSlot`/`slotIndexForPage`. Manual: resize/split-screen mid-read holds the page and the
   right mode. `assembleDebug`.

**Phase 4-B — List-detail library/series — ❌ REJECTED 2026-07-25 (all tasks dropped)**
*Built as `18b4135`, device-tested on the Tab S11, reverted as `ea79a33` — the scaffold crammed the
editorial library into a ~360 dp column with an empty detail pane (see §Pillar B / D4). Series detail
stays a pushed route; wide windows handled by the adaptive grid + hero + Pillar D max-width. Tasks 4–6
below are kept only as a record of what was attempted.*
4. ~~Parameterize `SeriesDetailScreen(seriesId)`~~ — **already done** (it takes `seriesId: Long`
   directly; the detail pane and the standalone `SERIES` route share the one composable). No work.
5. Add a `LibraryPaneScaffold` host at the **`LIBRARY`** destination (`NavigableListDetailPaneScaffold`
   + `rememberListDetailPaneScaffoldNavigator<Long>`): list = `LibraryScreen`, detail =
   `SeriesDetailScreen(navigator.contentKey)` with an **empty-pane placeholder when `contentKey` is
   null** (nothing selected — the `EXPANDED` first-open state); `onSeriesTap` →
   `navigator.navigateTo(Detail, id)`; detail `onBack` → `navigator.navigateBack()`. **Keep** `RECENTLY_ADDED`, `SERIES` (recently-added /
   `openMatch` deep-link), and `PAGES` as full-screen `NavHost` routes above the scaffold; `onComicTap`
   everywhere keeps setting `activeReaderInput` (reader overlay untouched). `assembleDebug`.
6. Verify + fix the cover→reader **shared-element** hand-off from the **detail pane** (D6) — the
   scaffold-destination-scope → reader-overlay-scope flight, checking the detail-pane cover's bounds
   survive pane clipping/animation; apply the EXPANDED-only-pane hybrid (route to the `SERIES`
   destination for the detail in `MEDIUM`/`COMPACT`) only if they don't. Confirm
   `NavigableListDetailPaneScaffold` predictive back + pane back. Manual on device.

**Phase 4-C — Keyboard navigation** *(tight brief — see §Pillar C)*
7. Pure `keyToReaderAction(key, type, direction): ReaderKeyAction?` returning an **intent**
   (Next/Previous/First/Last/ScrollForward/ScrollBackward/Exit) + unit tests (each key, both directions,
   RTL swap, unmapped → null). `assembleDebug`.
8. Add `focusRequester + focusable + onPreviewKeyEvent` **inside each pager** (not `LoadedReader` — there
   is no hoisted seek), applying the intent to that pager's own `pagerState`/`lazyListState` via its
   existing local seek; `Exit` → `gestureState.commitExit()`. Cover cards `.focusable()` + Enter-to-open
   in the grid (best-effort). Manual with the Book Cover Keyboard / DeX. `assembleDebug`.

**Phase 4-D — Resize survival, quality**
9. Re-assert `ImmersiveReaderEffect` on window change (key the effect on view/window identity) — no
   system bar leaks after a multi-window enter/exit. Manual: rotate / split-screen / DeX drag-resize —
   no recreate flash, no leaked bars. (Max content width is **build-and-eyeball, not spec'd** — see
   Pillar D; grid columns already `GridCells.Adaptive`; `configChanges` landed in Task 0.)
10. `ktlintFormat` / `ktlintCheck` clean; `test` green; full Tab S11 matrix pass (Verification); write
    `window-adaptivity-design.md`; flip the main plan's Phase 3.5 → ✅ and Phase 4 → 🔜/✅ markers.

## Dependencies

**None.** Everything needed is already on the classpath:

- List-detail: `androidx.compose.material3.adaptive:adaptive` + `adaptive-layout` +
  **`adaptive-navigation`** — all wired (`app/build.gradle.kts:120-122`, catalog `material3Adaptive =
  "1.2.0"`). Provides `ListDetailPaneScaffold`, `NavigableListDetailPaneScaffold`,
  `rememberListDetailPaneScaffoldNavigator`, `currentWindowAdaptiveInfo`, `WindowSizeClass`.
- Keyboard / focus: Compose `onPreviewKeyEvent`, `FocusRequester`, `focusable` (Compose foundation —
  present).
- `configChanges`: a manifest attribute only — no library.

No `libs.versions.toml` change, no new manifest permission.

## Open questions

Non-blocking (defaults chosen above), but worth your confirmation on review:

1. **Two-pane scope vs. risk (D4/D6).** **Resolved 2026-07-25 — rejected.** The scaffold was built and
   device-tested; it crammed the editorial library into a ~360 dp column with a dead empty detail pane
   (pattern mismatch — see §Pillar B / D4). No two-pane for the library; series detail stays a pushed
   route, and wide windows are filled by the adaptive grid + hero + Pillar D's max-content-width cap.
   (The hybrid was never worth landing once the clean version proved the premise wrong.)
2. **Spread breakpoint.** Auto-spread at `EXPANDED` (≈≥840 dp). Want it more aggressive (spread as soon
   as the window is landscape-ish and ≥ ~720 dp) or more conservative? Tunable; `EXPANDED` is the safe
   "two pages are actually readable" default.
3. **Volume-key paging (D8).** Confirm deferring it to a Phase 5 opt-in setting (vs. wanting it now).
   It's the one nav item that needs an Activity-level intercept.
4. **Where this plan lives.** Written as a feature plan doc per [[process]]; I can also expand the
   Phase 4 bullets in `docs/comic-reader-android-plan.md` inline and/or add a `[[window-adaptivity-plan]]`
   cross-link there, mirroring how Phase 3.5 references its sub-plans.

## Verification

- `.\gradlew.bat assembleDebug` after each task; `.\gradlew.bat ktlintCheck` and `.\gradlew.bat test`
  clean at each pillar boundary.
- **Unit:** `resolveReadingMode` (all width × pin × mode combinations); content-page preservation
  mapping (extend `SpreadLayoutTest`); `keyToReaderAction` (each key, RTL swap); `ReaderViewModel` —
  manual `SetReadingMode` sets the pin **and persists**; a (re)open/`OpenAdjacent` with a saved mode is
  pinned (window default no-ops); an unsaved-mode open is unpinned and takes the window default; an
  `auto = true` switch neither pins nor persists.
- **Manual (Tab S11 — the §10 matrix):**
  1. **Rotate** mid-read (portrait ⇄ landscape, full-screen): single ⇄ spread follows the window, the
     **same content page** stays on screen, no reload flash, immersive bars stay correct.
  2. **Split-screen 50/50** on a landscape-held tablet: the reader window is narrow → **single page**,
     not a cramped spread; resize the divider 30/70 ⇄ 70/30 → mode and columns track the live width
     with no recreate flash.
  3. **DeX on an external monitor:** library grid expands to more columns; a free-form reader window
     drag-resizes smoothly (no flash); the Book Cover Keyboard / external keyboard pages with
     arrows/space/Page keys and Home/End jumps to first/last; Esc exits.
  4. **List-detail:** in a wide window, tapping a series fills the detail pane beside the grid (no
     full-screen push); narrow window collapses to single-pane with working back/predictive-back; the
     cover→reader shared-element transition fires from **both** the grid and the detail pane.
  5. **RTL (manga):** keyboard reading-forward key maps to "next"; spread/RTL paging unaffected.
  6. **No regressions** from Phase 3.5: over-pull between volumes, the expandable page selector, and
     true-immersive bars all still work across each configuration above (no leaked visible bars after a
     multi-window enter/exit).