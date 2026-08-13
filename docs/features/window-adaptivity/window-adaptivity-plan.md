---
type: plan
feature: window-adaptivity
status: implemented
tags:
  - type/plan
  - status/implemented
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
>
> **Status note (2026-07-25, discovered 2026-07-30) — Pillar C's core shipped.** Commit `6430fe5`
> ("keyboard paging for DeX / hardware keyboards") landed Tasks 7–8 in full the same day Pillar B was
> reverted; this doc's Progress note was never updated to reflect it. A 2026-07-30 coherence pass
> re-verified §Pillar C and §Pillar D-remainder against the current source (Pillar C's line references
> had drifted; two Pillar A claims were also found stale — see the corrections inline), found three
> focus-arbitration gaps in the shipped keyboard wiring (Tasks 8a–8c) and one auto-repeat bug (8c), and
> fully spec'd the previously-unplanned pieces of Pillar D-remainder: a concrete `1800.dp`
> max-content-width (Task 9a) and a corrected immersion re-assert design (Task 9) — the original hook
> ("key on view/window identity") can never fire now that Task 0's `configChanges` keeps that identity
> stable across a resize. None of Pillar A/B changed; nothing here is built yet except the 07-25 core.
>
> **Status note (2026-07-30) — Tasks 8a–8c/9/9a built.** All five gaps/pieces the same-day coherence
> pass above found are now implemented: focus arbitration + webtoon grid truth + the exit re-entry
> latch (Tasks 8a–8c, `36a5e9a`), the immersion re-assert (Task 9, `bfee0ef`), and the max-content-width
> cap (Task 9a, `8a72d56`). `assembleDebug` / `test` / `ktlintCheck` all clean. **None of it is
> device-verified** — no emulator, external keyboard, or DeX monitor in the implementing session — so
> the manual matrix in §Verification is still fully outstanding for this slice. Pillars A/B unchanged.
>
> **Status note (2026-08-01) — Tasks 8a–8c device-verified on a physical Tab S11 Ultra; one real bug
> found and fixed (`5879576`).** Connected the tablet directly (`adb`) and drove the reader with real
> hardware-key injection (`input keyevent`), not just a read of the code. Confirmed baseline
> arrow-key paging and Escape-to-exit work, then found that **opening the page grid dropped keyboard
> focus entirely** instead of moving it to the grid — no Escape-to-collapse, no arrows. Root cause:
> `readerKeyboard`'s `.focusable(enabled = keysEnabled)` disables itself in the same recomposition
> that opens the grid (`gridExpanded` flips true), and that disable's focus-clear could land *after*
> `pageGridKeyboard`'s `requestFocus()`, silently wiping it out. Fix: defer the grid's request by one
> frame (`withFrameNanos {}` before `requestFocus()`) so it's always the last word. Re-verified on
> the device after the fix: opening the grid now lands real focus (confirmed via
> `uiautomator dump`'s `focused="true"`, not just visual guessing), Escape correctly collapses the
> grid without exiting the reader, a modal sheet still blocks keys while open, and focus correctly
> reclaims after the sheet closes (arrow-key paging resumes).
>
> **Residual gap found, not fixed — arrow-key traversal inside the expanded grid does not work.**
> `pageGridKeyboard`'s `requestFocus()` lands on the grid's wrapping `Column` (needed so its
> `onPreviewKeyEvent` sees Escape regardless of which descendant is focused), not on any individual
> `PageThumbnailCell` — so there is no focused cell for arrow keys to move from, and Compose does not
> do this automatically. The plan's original assumption that arrows would "fall through to the grid's
> own native focus traversal" doesn't hold: Compose has no automatic D-pad 2-D focus search between
> plain `clickable` siblings without an explicit `focusManager.moveFocus(...)` call wired to something
> currently focused. Confirmed on-device: repeated `DPAD_RIGHT` never moved the highlighted "current
> page" cell. A real fix needs per-cell focus wiring in `PageThumbnailGrid`/`PageThumbnailCell`, which
> is shared with `SeriesPageGridScreen` and must not gain reader-only keyboard behavior directly (same
> constraint that shaped `pageGridKeyboard`'s design) — scoped out of this pass; Escape-to-collapse
> and modal focus arbitration are the parts of Tasks 8a–8c this device pass actually verified.

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] Task 0 — `configChanges` resize survival (2026-07-15, device-verified 07-18)
- [x] Tasks 1–3 — Pillar A, window-aware reader
- [x] Pillar B — built as `18b4135`, **rejected on device**, reverted as `ea79a33`; series detail
      stays a pushed route
- [x] Tasks 7–8c — Pillar C keyboard / DeX navigation + focus arbitration (`6430fe5`, `36a5e9a`)
- [x] Tasks 9 / 9a — Pillar D immersion re-assert + max-content-width cap (`bfee0ef`, `8a72d56`)
- [x] Task 10 — Tab S11 verification matrix, write `window-adaptivity-design.md`, flip the phase
      markers (#31). Closes Phase 4. Device-verified 2026-08-13; see [[window-adaptivity-design]]
      §Device verification for the matrix and for the three cells that still want a real DeX monitor
      / split-screen session.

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

4. **No keyboard or volume-key navigation.** ~~Grepping the source finds zero `onKeyEvent` /
   `onPreviewKeyEvent` / volume-keycode handling.~~ **Shipped 2026-07-25 (`6430fe5`)** — see §Pillar C.
   §7 lists *"volume-key paging, keyboard shortcuts (DeX / Book Cover Keyboard)"* and the Phase 4
   bullet calls to *"wire up keyboard shortcuts for paging and navigation."* On DeX and with the Book
   Cover Keyboard the reader should page with the arrow keys without reaching for the screen.

5. **The activity recreates on every resize.** `MainActivity` calls `enableEdgeToEdge()` only
   (`MainActivity.kt:13-21`) and the manifest declares **no** `android:configChanges`
   (`AndroidManifest.xml:43-51`). So every rotation, split-screen enter/exit, and DeX drag-resize
   *recreates* the activity. For a pure-Compose single-activity app that means a teardown/rebuild
   flash mid-read on every resize tick — exactly what a smooth DeX window-drag must not do. The
   reader-immersion verification deliberately deferred "survives the configuration change" tuning to
   this phase ([[reader-immersion-plan]] Verification item 7).

What's already correct and should be **reused, not rebuilt**: `LibraryGrid` columns are already
width-derived — `GridCells.Adaptive(minSize = CoverCardMinWidth)` (`LibraryScreenContent.kt:437`,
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
- **A pure decision function**, shipped as `resolveReadingMode(width: WindowWidthSizeClass, isLandscape: Boolean, current: ReadingMode,
  userPinned: Boolean): ReadingMode` (4-arg — the original draft here omitted `isLandscape`; correcting
  the record): returns `current` when `userPinned` or when `current` is a continuous mode; otherwise
  maps width/orientation → `Spread`/`Single`. Pure ⇒ unit-tested (expanded/medium/compact × pinned/unpinned × each starting mode).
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
  index space changes (slot index vs content page). **As shipped, this is not the
  `slotIndexForPage`/`leadPageForSlot` conversion originally drafted here** — each pager simply
  re-initializes its own `pagerState`/`lazyListState` from `ReaderUiState.Loaded.currentPage` on the
  width-driven mode switch, which lands on the same content page without needing the slot-index
  helpers at all. Correcting the record; no further work implied.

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

> **✅ Core shipped 2026-07-25 (`6430fe5`).** Tasks 7 and 8 as originally written are done: the pure
> mapper, the per-pager wiring, and the library-grid finding ("no change needed"). What follows is the
> as-built record plus three focus-arbitration gaps a re-read of the shipped code found (Tasks 8a–8c).
> **Never run with a real keyboard** — no external keyboard in the implementing session.

**Core (shipped, pure, unit-tested).** `keyToReaderAction(key: Key, type: KeyEventType, direction: ReadingDirection): ReaderKeyAction?`
in `ui/reader/ReaderKeyAction.kt`. Returns an intent, never a page number — `Next` · `Previous` ·
`First` · `Last` · `ScrollForward` · `ScrollBackward` · `Exit`. `KeyDown` only, so one physical press
can't fire twice; an unmapped key returns null and stays unconsumed. RTL swaps **only the two arrow
keys** — Page Up/Down and Space are book-style "turn the page", direction-agnostic; Up/Down have no
reading direction to swap against. `ReaderKeyActionTest` covers every key in both directions, the RTL
swap, `KeyUp`, and unmapped keys.

**Wiring (shipped).** `ui/reader/ReaderKeyboard.kt` — split out of `SinglePager.kt` (already 411 lines,
over the 300 cap) — holds `Modifier.readerKeyboard(direction, gridExpanded, onAction)` plus three
appliers: `handlePagedKeyAction` (pagerState slot index), `handleWebtoonKeyAction` (one viewport per
step via `animateScrollBy` — panels tile continuously, there is no page-sized item), and
`handleContinuousHorizontalKeyAction` (one item per step; each item *is* a full-width page). Each of
the four pagers puts `readerKeyboard` on its root `Box` and applies the intent through the same call
its own `PageSelector.onSeekTo` already uses. `Exit` → `LocalReaderGestureState.current.commitExit()`
— the same recede as button/gesture back.

**Library grid (shipped as a no-op, deliberately).** `CoverCard`'s existing `combinedClickable`
delegates a `FocusableNode` and treats Enter / Space / DirectionCenter as a click; unhandled arrows and
Tab fall through to `AndroidComposeView`'s default focus search. Verified against the vendored Compose
Foundation 1.10.6 sources. No `.focusable()` was added and none is needed.

**Three gaps the shipped wiring leaves (Task 8a–8c).** All three come from one root cause: the pager
**takes** focus but never **gives it back**, and its `onPreviewKeyEvent` is an *ancestor* of the reader
chrome inside the same `Box` — and Compose dispatches preview key events root-down, so the pager sees
every key before any focused descendant does.

- **G1 — the pager swallows keys the chrome needs.** `PageSelector` (and its expanded
  `PageThumbnailGrid`) is a child of the same `Box` that carries `readerKeyboard`. `LaunchedEffect(gridExpanded)`
  stops *re-requesting* focus while the grid is open, but nothing moves focus off the pager, so the
  pager keeps consuming arrows and the thumbnail grid can never be traversed. Escape while the grid is
  open exits the whole reader instead of collapsing it.
- **G2 — focus is never reclaimed.** Tap a `YattaField` in an open sheet and focus leaves the pager;
  when the sheet closes, `LaunchedEffect(gridExpanded)` doesn't re-run, so keyboard paging is silently
  dead for the rest of the session. Sheets render in `GlassModalHost`'s sibling subtree, *outside* the
  reader overlay, so the pager also swallows Escape out from under an open `PageActionsSheet`/`ComicSheet`.
- **G3 — webtoon never reports its grid.** `WebtoonReader` is the one pager that doesn't take
  `gridExpanded`/`onGridExpandedChange`, so its `PageSelector` falls back to its own internal
  `rememberSaveable` expanded flag and `LoadedReader.gridExpanded` never learns the grid is open. Two
  consequences, one of them a **pre-existing bug unrelated to keyboards**: the 3-second chrome
  auto-hide (`ReaderScreenContent.kt:184`) fires while a webtoon reader is browsing thumbnails and
  takes the whole expanded grid with it. (`PageTracker`'s `GridButton` is rendered in both the
  horizontal and vertical branches, so webtoon genuinely can expand.)

**The fix (one gate, computed inside `readerKeyboard`).** Replace the `gridExpanded` parameter's role
with a single `keysEnabled = !gridExpanded && !modalOpen`, where `modalOpen` is read *inside*
`readerKeyboard` from `LocalGlassModalController.current?.isModalOpen == true` — the nullable local, not
`requireGlassModalController()`, so previews outside `GlassModalHost` still work and **no pager
signature changes**. Then:

- `.focusable(enabled = keysEnabled)` — declarative, and ordering-safe: deactivating a focused
  `FocusTargetNode` makes Compose drop focus by itself, so nothing has to race the grid's own request.
- `LaunchedEffect(keysEnabled) { if (keysEnabled) focusRequester.requestFocus() }` — unchanged shape,
  new key. This is what fixes G2: closing a sheet flips the gate back and reclaims focus.
- `onPreviewKeyEvent { if (!keysEnabled) false else … }` — fully transparent while chrome owns the keys.

Then the expanded thumbnail grid claims the keys the pager just released: `PageSelector` passes a new
`Modifier.pageGridKeyboard(onCollapse)` (also in `ReaderKeyboard.kt`) to `PageThumbnailGrid` — request
focus on composition, handle `Escape → onCollapse()`, return `false` for everything else so arrows fall
through to the grid's native focus traversal and Enter fires a cell's `clickable`. The modifier goes on
the **call site** in `PageSelector`, not inside `PageThumbnailGrid`, which is shared with
`SeriesPageGridScreen`.

**Escape precedence** then falls out of the gate, and mirrors the back precedence `LoadedReader` already
establishes (`BackHandler(enabled = gridExpanded)` → `PredictiveBackHandler(enabled = !gridExpanded && pageActionsIndex == null)`):
modal open ⇒ the pager is transparent and Escape does nothing (D15); grid expanded ⇒ collapse;
otherwise ⇒ `commitExit()`.

**Auto-repeat.** Holding an arrow now produces repeated `KeyDown`s — desirable for paging (concurrent
`scrollToPage` calls contend on the scroll `MutatorMutex`, later ones win, net effect is continuous
paging). It is **not** desirable for `Exit`: two `commitExit()` coroutines animate `exitProgress`
against each other for the ~300 ms recede. Add a re-entry latch to `ReaderGestureState.commitExit()`.
Safe to never reset it: the state is `remember(isPagedMode)`-scoped to `LoadedReader`, `commitExit()`
always ends in `onDismiss()`, and the overlay is disposed on exit, so the next open gets a fresh
instance.

**Known, accepted.** Tab moves focus from the pager to `ReaderTopBar`'s buttons (siblings, not
descendants of `readerKeyboard`), after which arrows traverse chrome instead of paging until the user
Tabs back. Standard focus behaviour; not worth engineering around.

**Device-only unknown (unchanged).** Whether DeX / the Book Cover Keyboard actually deliver these
`KeyEvent`s to the focused Compose node. The mapper is unit-proven; the wiring needs a real keyboard on
the Tab S11.

### Pillar D — Resize survival + wide-window tuning

- **`android:configChanges` on `MainActivity`** — ✅ shipped as Task 0 (`AndroidManifest.xml:48`),
  device-verified 2026-07-18.
- **Wide-window columns — ✅ already shipped.** Four grids share `GridCells.Adaptive(minSize = CoverCardMinWidth)`:
  `LibraryScreenContent.kt:437`, `SeriesDetailGrid.kt:89`, `RecentlyAddedScreen.kt:90` (and the reader's
  own `PageThumbnailGrid.kt:89` at 80 dp). Nothing to do here.
- **Re-assert immersion on window change — the original hook is wrong and must be replaced.**
  `ImmersiveReaderEffect` (`ui/reader/ImmersiveReaderEffect.kt`) is a `DisposableEffect(Unit)` for the
  cutout mode + bar behaviour plus a `LaunchedEffect(chromeVisible)` for hide/show. **The original
  advice below this bullet — "key the effect on view/window identity" — cannot work now that Task 0 has
  landed**: with `configChanges` the Activity is never recreated, so `LocalView.current`, the `Activity`,
  its `Window`, and the derived `WindowInsetsControllerCompat` all keep their identity across a
  multi-window enter/exit. Those keys can never fire. This is a purely *in-process* re-assert.

  The only in-process signal that a resize transition happened is the **window's size**. Use
  `currentWindowSize()` (`androidx.compose.material3.adaptive`) — already imported and used two files
  away in `ReaderScreenContent.kt:215` for Pillar A, and proven to update without a recreate by Pillar
  A's 2026-07-18 device pass. Shape (Task 9):
  - Keep the `DisposableEffect(Unit)` for the `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` window attribute
    and its restore-on-dispose. Do **not** re-assert that on resize — `window.attributes =` forces a
    relayout, and the `LayoutParams` survive a resize intact precisely because there's no recreate.
  - Move `controller.systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE` **out** of the
    `DisposableEffect` and into the re-assert effect — leaving multi-window can reset the behaviour as
    well as the visibility.
  - Re-key: `LaunchedEffect(controller, chromeVisible, currentWindowSize()) { behaviour; if (chromeVisible) show else hide }`.

  Cost of the coarse key: the effect restarts on every DeX drag-resize frame — three field writes, and
  `WindowInsetsControllerCompat.hide()/show()` short-circuits when the requested visibility is
  unchanged. Acceptable; do not add a debounce. Not unit-testable (needs a real `Window`); verification
  is manual (D16).
- **Max content width — spec'd, not eyeballed.** `widthIn(max = MaxContentWidth)`, with
  `val MaxContentWidth = 1800.dp` as a documented top-level val in `ui/designsystem/Spacing.kt` (the
  layout-geometry token home; same shape as `CoverCardMinWidth` / `HeroGroundOverhang`).

  **Why 1800.** The Tab S11 Ultra is 1848 × 2960 px at density 1.75 ⇒ **1056 × 1691 dp** (measured,
  [[hero-marquee-plan]]; the same figure `rememberHeroHeight`'s KDoc quotes). Its full-screen landscape
  window is therefore ~1691 dp wide. 1800 is the smallest round number strictly above that, which makes
  the cap a **provable no-op in every configuration of the device the hero was actually tuned on** —
  portrait, landscape, and every split-screen fraction of both — so it cannot regress a device-approved
  look. It engages only on an external DeX display wider than the tablet itself, which is exactly the
  surface no design pass has ever seen. If DeX turns out to report ≤1691 dp (it can run the external
  display at its own density), the cap is simply inert — that's the intended failure mode, not a bug.
  Tune the constant on device; the value is a `val` in one place.

  **What actually over-stretches, and why it's only the hero.** `YattaHero` is a `BoxWithConstraints`
  that derives everything from `maxWidth`: `coverWidth` is height-bound (`min(contentHeight * aspect, …)`,
  and `contentHeight` is capped by `rememberHeroHeight()`'s 520 dp ceiling), so the cover doesn't grow —
  but `titleWidth = contentWidth - coverWidth - gutter` grows without bound, and `HeroPosterTitle` picks
  *the largest ladder rung that fits it*. At 2560 dp a short title renders at the top rung on one line
  with the ghost numeral marooned in a void. That is the whole defect.

  **Exactly where (D10):**
  - `ui/library/LibraryScreenContent.kt:289-292` — `HeroCarousel`'s `modifier`:
    `Modifier.fillMaxWidth().align(Alignment.TopStart)` → `Modifier.widthIn(max = MaxContentWidth).align(Alignment.TopStart)`.
    Drop the `fillMaxWidth()`; `HeroCarousel`'s own root already does `modifier.fillMaxWidth().height(heroHeight)`,
    and applying it after the cap fills to 1800 rather than to the window.
  - `ui/library/SeriesDetailScreenContent.kt:205` — `YattaHero`'s `modifier`:
    `Modifier.align(Alignment.TopCenter).height(heroHeight)` → `Modifier.align(Alignment.TopStart).widthIn(max = MaxContentWidth).height(heroHeight)`.
    `TopStart`, not `TopCenter`: the grid below is **not** capped, so its first column starts at the
    leading edge; a centred hero would float its cover in mid-window while the grid's covers start at
    the far edge. (`Alignment.TopStart` is layout-direction-aware, so an RTL *locale* still does the
    right thing — unrelated to `ReadingDirection`.) The two heroes currently differ only because
    `fillMaxWidth()` made the alignment moot; capping makes it matter, so unify on `TopStart`.

  **Explicitly not capped:**
  - `HeroGround` (both call sites) stays full-bleed. It is the page's *ground* and its own KDoc's whole
    argument is that it reaches the true screen edges; a capped backdrop with bare canvas beside it is
    the bug, not the fix. (The in-flight `HeroGroundOverhang`/`AUTO_ADVANCE_MS` tuning tweaks are
    width-neutral and don't change this.)
  - The four `GridCells.Adaptive` grids stay unbounded (D10). More covers on a wider monitor is the
    correct behaviour, and leaving them uncapped is what lets the hero stay `TopStart`-aligned with no
    seam.
  - The "Recently added" rail (`LibraryScreenContent.kt:462-515`). It's a `LazyRow` inside a
    `maxLineSpan` item: a wider window shows *more* cards, it does not stretch anything. Its tinted
    `Surface` is a background, and a wider background holding more covers is right.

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

onPreviewKeyEvent ──gate: !gridExpanded && !LocalGlassModalController.isModalOpen  (Pillar C)
   └─▶ keyToReaderAction(key, type, direction) → handlePaged / handleWebtoon / handleContinuousHorizontal
                                                  (per-pager pagerState / lazyListState; Exit → commitExit)
   └─▶ gate false: pager transparent + non-focusable → expanded grid or open sheet owns the keys

AndroidManifest configChanges → NO recreate → view/window identity is STABLE  (Pillar D)
   └─▶ currentWindowSize() is the only in-process resize signal
        └─▶ LaunchedEffect(controller, chromeVisible, windowSize) → re-assert behaviour + hide/show

MaxContentWidth = 1800.dp → widthIn(max) on HeroCarousel + YattaHero only  (Pillar D)
   (HeroGround full-bleed; GridCells.Adaptive uncapped)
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
| D7 | Keyboard mechanism | **Shipped `6430fe5`.** Pure `keyToReaderAction` + `Modifier.readerKeyboard` (`FocusRequester` + `focusable` + `onPreviewKeyEvent`) on **each pager's** root Box | Activity `dispatchKeyEvent`; one hoisted handler on `LoadedReader` with pagers registering appliers into `ReaderGestureState` | Compose-local, testable, no Activity coupling. The hoisted variant is arguably the nicer architecture (and would fix the Tab-to-chrome wrinkle for free) but is a refactor of shipped, working code — declined per "no drive-by refactors". |
| D8 | Volume-key paging | **Deferred** (opt-in Phase 5 setting) | Include now | Needs an Activity keycode intercept outside Compose and conflicts with media volume; keep Phase 4 in the Compose key path. |
| D9 | Config-change handling | Add `android:configChanges` to `MainActivity` (no recreate; Compose relayouts); **sequenced first (Task 0)** | Default recreate + `rememberSaveable`; leave it in Pillar D order | Smooth DeX drag-resize, no reader reload flash, preserves pager/telephoto/immersive state; we use no resource qualifiers that need recreation. Landing it first makes Pillar A's live-resize behaviour observable. |
| D10 | Wide / external-monitor columns | Width-derived columns (✅ shipped, `GridCells.Adaptive`) **uncapped**; a separate `MaxContentWidth = 1800.dp` cap on the hero only | Cap the grid too; keep fixed `EXPANDED -> 5` | More covers on a wider monitor is right; capping the grid would also force the hero to centre and break leading-edge alignment. 1800 dp is the smallest round number above the Tab S11 Ultra's own 1691 dp landscape width — a provable no-op on the tuned device, engages only on a wider external monitor. |
| D11 | Phone / foldable | **Excluded** (keep sane single-pane/single-page `COMPACT` branch only) | Build phone polish + hinge layouts now | Plan defers them; the size-class structure makes adding them cheap later on hardware we'd actually own. |
| D12 | New dependencies | **None** | Add a window/keyboard helper lib | `material3-adaptive` (incl. `adaptive-navigation`), `WindowSizeClass`, and Compose key/focus APIs are all already present. |
| D13 | Keyboard focus arbitration | One gate `keysEnabled = !gridExpanded && !modalOpen`, read from `LocalGlassModalController` **inside** `readerKeyboard`; `focusable(enabled = …)` for the release, `LaunchedEffect(keysEnabled)` for the reclaim | `focusManager.clearFocus(force = true)`; leaving the shipped `gridExpanded`-only guard; `requireGlassModalController()` at each pager | The shipped guard stops *re-requesting* focus but never *releases* it, so the pager keeps swallowing arrows and Escape (G1/G2). Deactivating the focus target is ordering-safe against the grid's own request; the nullable local keeps previews and pager signatures untouched. `clearFocus` stays the contingency if the device pass shows focus sticking. |
| D14 | Escape precedence | Falls out of D13's gate: modal ⇒ pager transparent (no-op); grid ⇒ collapse via `pageGridKeyboard`; else ⇒ `commitExit()` | A global Escape handler on `GlassModalHost` calling `controller.dismissTopmost()` | Mirrors the back precedence `LoadedReader` already implements. **`dismissTopmost()` is the trap to avoid**: it pops the stack entry without running the caller's `onDismiss`, so the owning state (`showComicInfo`, `pageActionsIndex`) stays set and the sheet re-pushes on the next recomposition. |
| D15 | Escape-closes-a-sheet | **Out of scope.** Escape is inert while a modal is open | Wire Escape into `GlassSheet`/`AnchoredGlassSheet` beside their `PredictiveBackHandler(enabled = isTopmost)` | Doing it correctly means giving the sheet shell a focus target, which contends with autofocusing `YattaField`s in the search/match sheets. Sheets already close by scrim tap, back, and their own rows. Cheap to add later *in the shells*, using the same `requestDismiss` the predictive-back handler calls — never `dismissTopmost()` (D14). |
| D16 | Immersion re-assert key | `currentWindowSize()` (with `chromeVisible` and the controller) | View/window identity — **the plan's original prescription**; `ComponentActivity.addOnMultiWindowModeChangedListener`; observing the `systemBars` inset | Task 0's `configChanges` means the Activity — and therefore the view, window and insets controller — is never recreated, so identity keys can never fire. The multi-window listener misses divider drags and DeX windowed⇄maximized; the inset observer would fight a legitimate transient swipe-reveal. |

## Tasks

Compilable layers; `assembleDebug` after each, `ktlintCheck` + `test` clean at each pillar boundary,
per [[process]]. Task 0 (the `configChanges` one-liner) lands first so live resize is observable; then
A (smallest, highest payoff), then B (largest — navigation), then C, then D + quality.

> **Progress (2026-07-15, updated 2026-07-30):** **Phase 4-0 and Phase 4-A are implemented** (Tasks
> 0–3) — code + unit tests green (`assembleDebug` / `testDebugUnitTest` / `ktlintCheck` clean);
> device-verified 2026-07-18. **Pillar B was built and rejected 2026-07-25** (see §Pillar B / D4) —
> series detail stays a pushed route. **Pillar C is now fully implemented** — the core shipped
> 2026-07-25 (`6430fe5`); the three focus-arbitration gaps a 2026-07-30 coherence pass found are fixed
> as of the same day (Tasks 8a–8c, `36a5e9a`) — `assembleDebug` / `test` / `ktlintCheck` all green.
> **Pillar D is now fully implemented** — the wide-column task was already shipped (grid is
> `GridCells.Adaptive(minSize = CoverCardMinWidth)` everywhere via the Cover Layout Revisit); the
> immersion re-assert (Task 9, `bfee0ef`) and the max-content-width cap (Task 9a, `8a72d56`) both
> landed 2026-07-30. **None of Tasks 8a–8c/9/9a is device-verified — no emulator or external
> keyboard/DeX monitor in the implementing session for any of them.**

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

**Phase 4-C — Keyboard navigation** *(see §Pillar C for the full as-built record)*
7. ✅ *done 2026-07-25 (`6430fe5`).* Pure `keyToReaderAction(key, type, direction): ReaderKeyAction?`
   in `ui/reader/ReaderKeyAction.kt` + `ReaderKeyActionTest` (every key, both directions, RTL swap,
   `KeyUp` no-op, unmapped → null).
8. ✅ *done 2026-07-25 (`6430fe5`).* `Modifier.readerKeyboard` + `handlePagedKeyAction` /
   `handleWebtoonKeyAction` / `handleContinuousHorizontalKeyAction` in `ui/reader/ReaderKeyboard.kt`,
   wired into all four pagers in `ui/reader/SinglePager.kt`; `Exit` → `commitExit()`. Library grid
   needed no change (`CoverCard`'s `combinedClickable` already delegates a `FocusableNode` and handles
   Enter/Space/DirectionCenter). **Not device-verified.**
8a. ✅ *done 2026-07-30 (`36a5e9a`), device-verified 2026-08-01.* **Focus arbitration (D13).** In `ReaderKeyboard.kt`, replace the `gridExpanded` guard with
    `keysEnabled = !gridExpanded && LocalGlassModalController.current?.isModalOpen != true`:
    `.focusable(enabled = keysEnabled)`, `LaunchedEffect(keysEnabled) { if (keysEnabled) focusRequester.requestFocus() }`,
    and an early `false` from `onPreviewKeyEvent` when the gate is closed. Keep the parameter named
    `gridExpanded` so no pager signature changes. `assembleDebug`. On-device (Tab S11 Ultra, real
    `input keyevent` injection): a modal sheet correctly blocks keys while open and focus correctly
    reclaims after it closes (arrow-key paging resumes) — confirmed.
8b. ✅ *done 2026-07-30 (`36a5e9a`), device-verified + one bug fixed 2026-08-01 (`5879576`).* **Webtoon grid truth (G3) + grid keyboard.** Thread `gridExpanded` / `onGridExpandedChange` into
    `WebtoonReader` exactly like the other three pagers and pass them to its `PageSelector`, so
    `LoadedReader` owns one grid-open truth for all four modes. **This also fixes a pre-existing,
    keyboard-unrelated bug**: the 3-second chrome auto-hide (`ReaderScreenContent.kt:184`) currently
    fires while a webtoon reader is browsing thumbnails and takes the expanded grid with it. Then add
    `Modifier.pageGridKeyboard(onCollapse)` in `ReaderKeyboard.kt` (request focus on composition;
    `Escape → onCollapse()`; `false` for everything else) and apply it to `PageThumbnailGrid`'s
    `modifier` **at the `PageSelector` call site** (`PageSelector.kt:78-91`), not inside
    `PageThumbnailGrid` — that composable is shared with `SeriesPageGridScreen`. `assembleDebug`.
    **Device pass found the grid's `requestFocus()` was silently losing a race against the pager's
    own disable, dropping focus entirely** (no Escape-to-collapse); fixed by deferring the request one
    frame past the disable (`withFrameNanos {}`, `5879576`) — re-verified working after the fix.
    **Arrow-key traversal between grid cells still doesn't work** (focus lands on the grid's wrapping
    `Column`, not any cell — see the 2026-08-01 status note above) and is out of scope for this task;
    only Escape-to-collapse was ever spec'd as verifiable here.
8c. ✅ *done 2026-07-30 (`36a5e9a`).* **Exit re-entry latch.** Add a `private var exiting` guard to `ReaderGestureState.commitExit()`
    (`ReaderGestureState.kt:111`) so held-Escape auto-repeat can't run two `exitProgress` animations
    against each other. Never reset: the state is `remember(isPagedMode)`-scoped to `LoadedReader`,
    `commitExit()` always ends in `onDismiss()`, and the overlay is disposed on exit. Manual verification
    (hold Escape, watch for a clean single recede). `assembleDebug`.

**Phase 4-D — Resize survival, wide-window polish, quality**
9. ✅ *done 2026-07-30 (`bfee0ef`).* **Re-assert immersion (D16).** In `ui/reader/ImmersiveReaderEffect.kt`: keep the `DisposableEffect(Unit)`
   for the cutout-mode attribute and its restore; move `systemBarsBehavior` into the visibility effect;
   re-key that effect to `LaunchedEffect(controller, chromeVisible, currentWindowSize())`. Do **not**
   re-assert the window attribute (a `window.attributes =` write per resize frame forces a relayout,
   and the `LayoutParams` survive without a recreate). Manual: rotate / split-screen enter-exit / DeX
   drag-resize — no recreate flash, no leaked bars. `assembleDebug`.
9a. ✅ *done 2026-07-30 (`8a72d56`).* **Max content width (D10).** Add `val MaxContentWidth = 1800.dp` to `ui/designsystem/Spacing.kt`
    with the Tab S11 Ultra 1691 dp rationale in its KDoc. Apply `widthIn(max = MaxContentWidth)` at
    exactly two call sites — `LibraryScreenContent.kt:289-292` (`HeroCarousel`, drop the redundant
    `fillMaxWidth()`) and `SeriesDetailScreenContent.kt:205` (`YattaHero`, `TopCenter` → `TopStart`).
    Leave `HeroGround`, the four `GridCells.Adaptive` grids, and the "Recently added" rail uncapped.
    `assembleDebug`; then look at it on the DeX monitor and nudge the one constant.
10. `ktlintFormat` / `ktlintCheck` clean; `test` green; full Tab S11 matrix pass (Verification); write
    `window-adaptivity-design.md` covering Task 0 + Pillars A/C/D and the Pillar B autopsy; flip the
    main plan's Phase 3.5 → ✅ and Phase 4 → ✅ markers. Optional cleanup, not required to close the
    phase: `SinglePager.kt` (411 lines) and `LibraryScreenContent.kt` (623 lines) are both over the
    300-line file cap.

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
  mapping (extend `SpreadLayoutTest`); `keyToReaderAction` (each key, RTL swap) — ✅ green,
  `ReaderKeyActionTest`, 7 cases; `ReaderViewModel` — manual `SetReadingMode` sets the pin **and
  persists**; a (re)open/`OpenAdjacent` with a saved mode is pinned (window default no-ops); an
  unsaved-mode open is unpinned and takes the window default; an `auto = true` switch neither pins nor
  persists. No new pure surface is added by Tasks 8a–8c or 9/9a — focus arbitration, the immersion
  re-assert, and the width cap are all Compose/window-level and verified on device only.
- **Manual (Tab S11 — the §10 matrix):**
  1. **Rotate** mid-read (portrait ⇄ landscape, full-screen): single ⇄ spread follows the window, the
     **same content page** stays on screen, no reload flash, immersive bars stay correct.
  2. **Split-screen 50/50** on a landscape-held tablet: the reader window is narrow → **single page**,
     not a cramped spread; resize the divider 30/70 ⇄ 70/30 → mode and columns track the live width
     with no recreate flash.
  3. **DeX on an external monitor:** library grid expands to more columns; a free-form reader window
     drag-resizes smoothly (no flash); the Book Cover Keyboard / external keyboard pages with
     arrows / Space / Page Up / Page Down and Home/End jumps to first/last; Esc exits. **Then the
     arbitration cases (D13/D14):** with the thumbnail grid open, arrows move *within the grid*, Enter
     opens the focused page, Esc collapses the grid (and does **not** exit the reader); repeat in
     **webtoon**, where the grid must also survive the 3-second chrome auto-hide (G3/8b); with a
     `PageActionsSheet` or `ComicSheet` open, arrows and Esc do nothing to the pager underneath; after
     closing that sheet, arrow paging works again without reopening the comic; hold Esc down — one
     clean recede, no stutter (8c).
  4. **Max content width (D10/9a):** on the DeX monitor the hero's poster title stops climbing the
     ladder and the marquee holds its Tab-S11 proportions, while the grid below keeps gaining columns;
     the hero's leading edge still lines up with the grid's first column (no centred-hero seam);
     `HeroGround` still bleeds to both true screen edges. On the tablet itself — portrait, landscape,
     and both split-screen fractions — the hero is **pixel-identical to before the cap** (that's the
     1800 dp choice being a no-op; if anything moved, the number is wrong).
  5. **RTL (manga):** keyboard reading-forward key maps to "next" (Left under RTL); Page Up/Down and
     Space stay direction-agnostic; spread/RTL paging unaffected.
  6. **No regressions** from Phase 3.5: over-pull between volumes, the expandable page selector, and
     true-immersive bars all still work across each configuration above — specifically, **no system bar
     leaks visible after a multi-window enter/exit or a DeX drag-resize (D16)**, in either chrome state.