---
type: design
feature: window-adaptivity
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/window-adaptivity
---

# Window Adaptivity - Design

Phase 4. Built across 2026-07-15 → 07-30, device-verified in two passes (2026-08-01 keyboard/focus,
2026-08-13 the full matrix). See [[window-adaptivity-plan]] for the rationale and the decision table;
this doc records what was actually built and what the device pass proved.

The phase makes the same app code look right across a *range of window sizes* rather than only
full-screen 2560×1600 — the rotation / split-screen / DeX requirement in
`docs/comic-reader-android-plan.md` §1a.

## Overview

Four pillars were planned. **Three shipped, one was built and rejected on device evidence.**

| Pillar | Outcome |
|---|---|
| 0 — `configChanges` resize survival | Shipped `AndroidManifest.xml`, landed first so live resize was observable at all |
| A — window-aware reader (spread ⇄ single) | Shipped |
| B — list-detail library/series | **Rejected.** Built (`18b4135`), device-tested, reverted (`ea79a33`) |
| C — keyboard / DeX navigation | Shipped, plus three focus-arbitration fixes and two device-found bugs |
| D — resize survival, wide-window tuning | Shipped |

## What was built

### Task 0 — no activity recreate

`android:configChanges=screenSize|smallestScreenSize|screenLayout|orientation|keyboardHidden|keyboard|density|uiMode`
on `MainActivity`. A pure-Compose single-activity app relayouts from the updated
`LocalConfiguration` / `currentWindowAdaptiveInfo` without a teardown, so a DeX drag-resize or a
rotation mid-read no longer flashes. Everything downstream depends on this: without it each resize
recreated the activity and Pillar A's behaviour could not be observed.

Its second-order consequence shaped D16 — with no recreate, the view, window and insets controller
keep their identity across a resize, so any effect keyed on that identity can *never* fire.

### Pillar A — the reader follows the window, not the device

`resolveReadingMode(width, isLandscape, current, userPinned)` (`ui/reader/ReadingModeResolver.kt`) is
a pure function, unit-tested across every combination:

```kotlin
if (userPinned) return current
if (current == WebtoonVertical || current == ContinuousHorizontal) return current
val fitsTwoPages = width == WindowWidthSizeClass.EXPANDED && isLandscape
return if (fitsTwoPages) ReadingMode.Spread else ReadingMode.Single
```

The trigger is the **window's** width class, not `LocalConfiguration.orientation` — a 50/50
split-screen on a landscape-held tablet is a narrow window, and forcing a spread into it was the
original defect.

Reconciliation with the user's choice (D2/D2a), all three rules shipped:

- a manual `SetReadingMode` from the chrome sets the pin **and** persists;
- `open()` treats a *persisted* mode as already pinned, so the window default never silently
  overrides a prior explicit choice;
- automatic switches emit `SetReadingMode(auto = true)`, which neither pins nor persists — a transient
  window-driven flip cannot pollute the per-comic `ComicSettingsStore`.

Content page is preserved across the flip by each pager re-initialising its own
`pagerState`/`lazyListState` from `ReaderUiState.Loaded.currentPage` — **not** by the
`slotIndexForPage`/`leadPageForSlot` conversion the plan originally drafted (D3 as written is
superseded by the simpler as-built form).

### Pillar B — rejected, and why it stays rejected

`LibraryPaneScaffold` on `NavigableListDetailPaneScaffold` was built and reverted the same day.
`ListDetailPaneScaffold` gives the list pane a fixed ~360 dp rail because it assumes the list pane is
a *list-shaped* thing. The library home is not a list — it is a hero cover, a "Recently added" rail,
and an adaptive N-column grid — so it was crushed into a narrow column beside a detail pane that sat
empty until something was tapped. A pattern mismatch, not a tunable breakpoint.

**Series detail stays a pushed route.** Wide windows are filled by the adaptive grid columns, a larger
hero, and Pillar D's max-content-width cap instead. Recorded here so nobody re-attempts the naive
"library grid = list pane" scaffold.

### Pillar C — keyboard navigation and focus arbitration

`keyToReaderAction(key, type, direction)` (`ui/reader/ReaderKeyAction.kt`) is pure and returns an
intent — `Next` · `Previous` · `First` · `Last` · `ScrollForward` · `ScrollBackward` · `Exit` — never
a page number. `KeyDown` only. **RTL swaps only the two arrow keys**; Page Up/Down and Space are
book-style "turn the page" and stay direction-agnostic.

`Modifier.readerKeyboard` (`ui/reader/ReaderKeyboard.kt`) wires it into all four pagers, with three
appliers for the paged / webtoon / continuous-horizontal cases.

Arbitration (D13) is one gate computed inside the modifier:

```kotlin
keysEnabled = !gridExpanded && LocalGlassModalController.current?.isModalOpen != true
```

`.focusable(enabled = keysEnabled)` releases focus declaratively (deactivating a focus target makes
Compose drop focus by itself, so nothing races the grid's own request), `LaunchedEffect(keysEnabled)`
reclaims it when a sheet closes, and `onPreviewKeyEvent` returns early when the gate is shut. Escape
precedence falls out of the gate: modal open ⇒ inert; grid expanded ⇒ collapse; otherwise ⇒
`commitExit()`.

Two bugs the device found rather than the code review:

- **Opening the page grid dropped keyboard focus entirely** (2026-08-01). `readerKeyboard`'s
  `.focusable(enabled = …)` disables itself in the same recomposition that opens the grid, and that
  disable's focus-clear could land *after* `pageGridKeyboard`'s `requestFocus()`. Fixed by deferring
  the grid's request one frame (`withFrameNanos {}`, `5879576`).
- **Arrow traversal between grid cells never worked** — focus landed on the grid's wrapping `Column`,
  and Compose does no automatic 2-D focus search between plain `clickable` siblings. Closed later as
  #22/#43; verified working 2026-08-13.

### Pillar D — resize survival and wide windows

- **Immersion re-assert (D16).** `ImmersiveReaderEffect` keeps its `DisposableEffect(Unit)` for the
  cutout-mode window attribute, moves `systemBarsBehavior` into the visibility effect, and re-keys
  that effect on `LaunchedEffect(controller, chromeVisible, currentWindowSize())`. `currentWindowSize()`
  is the only in-process signal that a resize happened, precisely because Task 0 removed the recreate.
  The window attribute is deliberately *not* re-asserted per resize frame — a `window.attributes =`
  write forces a relayout and the `LayoutParams` survive anyway.
- **Wide columns** needed no work: four grids already share
  `GridCells.Adaptive(minSize = CoverCardMinWidth)`, so they gain columns with width for free, and they
  stay **uncapped** (D10) — more covers on a wider display is the correct behaviour.
- **Max content width.** `MaxContentWidth = 1800.dp` in `ui/designsystem/Spacing.kt`, applied with
  `widthIn(max = …)` at exactly two call sites — `HeroCarousel` in `LibraryScreenContent.kt` and
  `YattaHero` in `SeriesDetailScreenContent.kt` (whose alignment also moved `TopCenter` → `TopStart`
  so the hero's leading edge lines up with the uncapped grid's first column). `HeroGround` stays
  full-bleed: it is the page's *ground* and a capped backdrop with bare canvas beside it would be the
  bug. 1800 dp is the smallest round number above the Tab S11 Ultra's own 1691 dp landscape width, so
  the cap is a provable no-op on the device the hero was tuned on and engages only on something wider.

## Device verification

Two passes on a physical Tab S11 Ultra (SM-X930), driven over `adb` with real key injection and
`uiautomator` bounds — never eyeballed from a screenshot.

**2026-08-01** — keyboard paging, Escape-to-exit, modal focus arbitration, focus reclaim after a sheet
closes. Found and fixed the grid focus-drop bug above.

**2026-08-13** — the remaining matrix, on debug build of `02bc3e9`:

| Cell | Result |
|---|---|
| Rotate mid-read, portrait ⇄ landscape | Single ⇄ Spread follows the window; **page 10 held across three round-trips**, no drift |
| Spread rendering | Landscape shows a genuine two-page spread (printed pages 11 ‖ 10, RTL order) |
| Live resize across the breakpoint | 2960 px (1691 dp) ⇒ Spread · 1400 px (800 dp, still landscape-shaped) ⇒ **Single** · 1200 px ⇒ Single · 2000 px (1143 dp) ⇒ Spread. Content page held at 10 through every step |
| Keyboard paging | Page Up/Down, Space, Home (→1), End (→188) all correct and direction-agnostic |
| RTL key mapping | On a `YesAndRightToLeft` comic the reading-forward key is **Left**; Right correctly clamps at page 1 |
| Arrow traversal in the page grid | Focus steps cell to cell (`[198,771]` → `[350,771]` → `[502,771]` → `[654,771]`) |
| Escape with the grid open | Collapses the grid, **stays in the reader**, paging resumes |
| Keys under an open modal | Page Up/Down and arrows do nothing to the pager (page stayed at 4 across both), Escape inert, panel stays open |
| Focus reclaim after modal close | Page still 4 on close, next Page Down → 5 — the pager took its keys back |
| Held Escape (8c latch) | One clean exit to series detail, no crash |
| Max content width | At 2960 dp the grid gained columns (15 across), hero content stayed leading-aligned and did not stretch, `HeroGround` still bled to both edges |

### Not covered, and why

- **No real DeX external monitor and no real split-screen.** The width cells were driven with
  `wm size` / `wm density` overrides instead. This exercises the same input the code consumes —
  `WindowWidthSizeClass` off the window's own width — but it is a simulation, and a DeX-specific
  windowing bug would not show up this way.
- **Webtoon's grid surviving the 3-second chrome auto-hide (G3)** was not re-run this pass.
- **Immersive bar leaks after a true multi-window enter/exit (D16)** were not exercised; rotation
  round-trips leaked nothing, which is weaker evidence than the plan asked for.

### Chrome visibility across rotation

The 2026-08-10 audit's one missed tap was Back auto-hiding across a rotation mid-read (#25).
**Decision (2026-08-12): auto-hide stays — it is the immersion behaviour — but a rotation is not
treated as a reading interaction.** The 3-second auto-hide `LaunchedEffect` in
`ReaderScreenContent.kt` is deliberately *not* keyed on window size, width class, or orientation:
`chromeVisible` is a ViewModel-owned boolean only flipped by a tap or by that countdown's own
`delay(3_000)`, and Task 0's no-recreate guarantee means there is no teardown/rebuild path that
could reset it either. A config change is therefore a structural no-op for the timer — it neither
restarts it (rotation extending visible chrome) nor fires it early — so chrome visible before a
rotation stays visible immediately after one. What is *not* solved, by design: if the countdown
already had very little time left when the rotation started, it can still legitimately expire
moments later, same as it would have with no rotation at all — that is the existing auto-hide
behaviour working as intended, not a config-change regression. A `never auto-hide` setting was
explicitly deferred as the follow-up if this still feels wrong in use.

Not proven by an automated test: `currentWindowSize()`/`currentWindowAdaptiveInfo()` read the real
hosting window, and `createComposeRule()`'s default test host doesn't declare `configChanges`, so a
Robolectric `RuntimeEnvironment.setQualifiers()` mid-test would recreate that host — the opposite of
what `MainActivity` actually does. Faithfully exercising this needs a real device or GMD rotation,
not a bespoke unit-test seam; verification is on-device (adb) rotation, not yet re-run since #25.

## Known gaps

None blocking the phase. The three items above are the honest remainder — they want a DeX monitor and
a real split-screen session rather than more code, and they are tracked as **#85**.
