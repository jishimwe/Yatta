---
type: plan
feature: reader-gestures
status: planned
tags:
  - type/plan
  - status/planned
  - feature/reader-gestures
---

# Reader Gestures — Plan

A focused pass that turns the reader's *touch surface* into a designed object: a tactile
**drag-down-to-dismiss**, a **drag-up page grid**, and a **long-press page-actions** sheet. These sit
on top of the gestures the reader already has (tap-to-chrome, pinch/double-tap zoom, swipe paging,
boundary over-pull) without disturbing them — the win is that the most common reader intents (leave,
jump, act on this page) become direct manipulation instead of chrome hunting.

This is the gesture half of the §7 reading-experience spec and the §4 "ambition pass" tactility. It
builds directly on [[reader-immersion-design]] (the over-pull + page-selector + immersive melt that
already shipped) and [[reader-engine-design]] (the telephoto zoom surface these gestures must
coexist with).

## Context

The reader's interaction model today (verified in code, 2026-06-27):

| Gesture | Effect | Owner |
|---|---|---|
| Single tap | Toggle chrome (auto-hides ~3s) | telephoto `zoomable(onClick)` in `PageImageSurface` |
| Pinch / double-tap | Tile-decoded zoom + pan | telephoto `zoomable` |
| Horizontal swipe | Page turn (RTL-aware) | `HorizontalPager` (`SinglePager`/`SpreadPager`) / `LazyRow` (`ContinuousHorizontalReader`) |
| Vertical scroll | Advance | `LazyColumn` (`WebtoonReader`) |
| Over-pull past edge | Peek + open adjacent volume | `BoundaryOverpull` (`NestedScrollConnection`) |
| Slider / grid icon | Seek / open thumbnail grid | `PageSelector` (chrome) |

Three intents have no direct gesture: **leaving** the reader (only the top-bar back arrow / system
back), **jumping** via the page grid (only the `GridView` icon inside chrome — the grid itself is
already built in `PageSelector`'s expanded state), and **acting on a page** (nothing). This feature
adds a gesture for each.

**The hard part is arbitration, not animation.** Every new gesture here lives on the **vertical
axis**, and the vertical axis is contested:

| Mode | Reading axis | Vertical axis | Over-pull axis | Vertical free for new gestures? |
|---|---|---|---|---|
| Single / Spread | Horizontal | — | Horizontal | ✅ (when not zoomed) |
| ContinuousHorizontal | Horizontal | — | Horizontal | ✅ (when not zoomed) |
| **WebtoonVertical** | **Vertical** | reading + over-pull | Vertical | ❌ fully taken |

Two gates fall out of this and constrain the whole feature:

1. **Paged modes only.** Drag-down-dismiss and drag-up-grid attach to Single, Spread, and
   ContinuousHorizontal — **never** Webtoon, where vertical is the reading axis and the over-pull
   already owns top/bottom. Webtoon keeps the back arrow, system/predictive back, the over-pull, and
   the grid icon. (User decision, 2026-06-27.)
2. **Not-zoomed only.** When the current page is zoomed in (`telephoto zoomFraction > 0`), a vertical
   drag means *pan the image* and belongs to telephoto. The dismiss/grid detector must be inert
   whenever the current page is zoomed, and long-press must not fire mid-pan.

A third constraint is ownership: telephoto's `zoomable` is a greedy gesture detector. Tap and
long-press should ride **through telephoto's own `onClick` / `onLongClick`** (the modifier already
exposes both — today only `onClick` is wired). The cross-axis drag is the one genuinely new detector,
and getting it to coexist with telephoto's transform detector is the main risk (see Decisions D5 and
the Approach risk note) — this is the analogue of the "leftover-scroll capture" risk that
[[reader-immersion-plan]] flagged for the over-pull.

## Scope

**Included:**

- **Drag-down to dismiss** — an interactive, finger-tracking exit in paged modes: the page surface
  translates down, scales down slightly, corners round, and a scrim fades from black to transparent
  revealing the library/series screen beneath. Release past threshold commits `onBack()` (the existing
  `SharedTransitionLayout` cover↔reader shared element settles the page back into its cover); below
  threshold it springs back. Reduced-motion-safe. Optionally driven by **predictive back** for a native
  edge-swipe exit using the same progress.
- **Drag-up page grid** — an upward cross-axis drag in paged modes expands the existing `PageSelector`
  thumbnail grid as a draggable sheet (same detector as dismiss, opposite sign). A downward drag /
  back / tap-scrim collapses it.
- **Long-press page actions** — long-pressing a page (via telephoto `onLongClick`) opens a
  `ModalBottomSheet` of actions for **that page**: share/export the page image, page info, set as series
  cover. Bookmark is stubbed as a forward seam for Phase 4 metadata.
- **Gesture arbitration layer** — one place that decides, per drag, whether telephoto (zoom/pan), the
  pager (page turn), the over-pull (adjacent volume), or the new cross-axis detector (dismiss/grid)
  owns the pointer — gated on mode + zoom. Tap and long-press stay on telephoto's callbacks.
- **Tests** — pure threshold/direction-resolution logic (drag delta + velocity → commit | grid |
  cancel) unit-tested; the page-actions action set unit-tested; reduced-motion branch where
  unit-testable. Gesture coexistence itself is device-verified (not unit-testable).

**Excluded (deferred, with rationale):**

- **Tap-to-turn edge zones** (left=prev / right=next / center=chrome). User chose to keep
  *tap = chrome* (2026-06-27). The arbitration layer leaves room to add zones later behind a setting,
  but they are **not** in this pass — reassigning tap is a behaviour change we deliberately defer.
- **Webtoon vertical dismiss / grid gestures.** The axis is fully taken (reading + over-pull). Webtoon
  keeps button/predictive-back + over-pull + grid icon (user decision). Revisit only if a non-conflicting
  affordance (e.g. a top grabber) is wanted.
- **Pinch-to-close** (pinch the whole page below min zoom to dismiss). It fights telephoto's pinch,
  which owns the pinch gesture for zoom; not worth the conflict when drag-down already covers dismiss.
- **Volume-key / keyboard paging.** Inputs, not touch gestures; belong with a future settings/input
  pass, not here.
- **Cross-series dismiss targets / multi-select / drag-to-reorder pages.** Out of a reader-gesture
  scope.
- **Full bookmark persistence.** The long-press sheet exposes a bookmark action as a stub; the Room
  schema + UI for saved pages is its own feature.

## Approach

Three gesture pillars (A–C) over one shared arbitration core. Each is built and verified incrementally
per [[process]] (model → core → UI → tests); none requires a new dependency in the default path (see
Dependencies). Pillar C is independent and lowest-risk (it rides an existing telephoto callback) and
can land first; Pillars A and B share the cross-axis detector and land together.

### Arbitration core — who owns the pointer

A single decision layer keeps the four drag consumers from fighting:

- **Tap → `onClick`** and **long-press → `onLongClick`**, both on telephoto's `zoomable` modifier in
  `PageImageSurface` (the long-press param is currently unused). No competing tap detector.
- **Pinch / zoom-pan → telephoto**, always. When zoomed, telephoto owns *all* drags.
- **Horizontal page turn → the pager/`LazyRow`**, as today.
- **Adjacent-volume over-pull → `BoundaryOverpull`** at the horizontal boundary, as today.
- **Cross-axis (vertical) drag → the new detector**, enabled **only** when
  `mode ∈ {Single, Spread, ContinuousHorizontal}` **and** the current page's `zoomFraction == 0f`
  (or null). Signed: drag **down → dismiss** (Pillar A), drag **up → grid** (Pillar B).

**Zoom gate plumbing.** The zoom state lives per-page inside `PageImageSurface`
(`rememberZoomableState().zoomFraction`). The cross-axis detector is therefore most naturally placed
on the **page surface itself**, gated on `zoomFraction == 0f` — so each page knows its own zoom and no
zoom signal needs hoisting. Place the detector's `pointerInput` **outside** `.zoomable` in the modifier
chain (or run it on `PointerEventPass.Initial`) so it gets first crack at the vertical drag; a detector
chained *after* `.zoomable` processes later and telephoto, being greedy, tends to win (see the risk note
and D5).

The detector reports signed drag deltas / release + the long-press index **upward** via callbacks
(`onCrossAxisDrag(delta)`, `onCrossAxisRelease(velocity)`, `onLongPress(index)`). The bubble path is not
one hop: `PageImageSurface` → `ReaderPage` → the pager content lambda → the **per-mode pager**
(`SinglePager` / `SpreadPager` / `ContinuousHorizontalReader`) → `LoadedReader`, which owns the
exit/grid state and applies the *animation* to the whole pager container + scrim (dismiss must move the
entire reading surface, not one page). Because that's three callbacks threaded four layers deep through
three modes, prefer a small **shared gesture-state holder** (a `remember`ed object or `CompositionLocal`
scoped to `LoadedReader`) over plumbing three lambdas through every signature — see D15.

> **Risk — telephoto may swallow the vertical drag.** telephoto's transform detector can consume a
> vertical drag even at min zoom (it supports an over-pan / spring-back), in which case the sibling
> detector never sees it. This is the single most likely thing not to work first try. Mitigation order:
> (1) place the cross-axis `pointerInput` **outside** `.zoomable` (or on `PointerEventPass.Initial`) so
> it claims the gesture only after a vertical touch-slop and only when `zoomFraction == 0f`, leaving
> horizontal slop to the pager and pinch to telephoto;
> (2) if telephoto still wins, disable its min-zoom over-pan or fall back to telephoto's
> `flick-to-dismiss` artifact for Pillar A (a new dependency — see D5). Validate the claim path on
> device before tuning thresholds.

### Pillar A — Drag-down to dismiss

- A `LoadedReader`-level `exitProgress` (`Animatable`, 0..1) is driven by downward cross-axis drag
  (`progress = (dragY / dismissDistance).coerceIn(0,1)`). It applies, via `graphicsLayer` on the pager
  container: `translationY = progress * dragY`, `scaleX/Y = lerp(1f, ~0.9f, progress)`, a growing corner
  radius, and a **scrim alpha = lerp(1f, 0f, progress)** over the black background so the underlying
  library/series screen shows through as you pull.
- **Commit / cancel** is a pure decision: release with `progress > COMMIT_FRACTION` (≈0.35) **or**
  downward `velocity > FLING_THRESHOLD` → commit; else spring back to 0 via `Motion.spatial`. The
  decision function `resolveDismiss(progress, velocity): Dismiss | Cancel` is pure ⇒ unit-tested.
- **Commit hands off to the existing exit.** On commit, call the reader's `onBack()` — the
  `SharedTransitionLayout` cover↔reader shared element (already wired for entry) settles the page back
  into its library cover. The interactive drag is the new part; the final settle reuses what exists.
  - *Seam to watch:* the page is translated by `graphicsLayer` during the drag, but the shared-element
    start bounds are the composable's layout bounds. If the hand-off jumps, prefer driving the same
    `exitProgress` from **`PredictiveBackHandler`** instead (below), whose completion triggers the nav
    pop + shared transition natively from the current visual state.
- **Predictive back (same progress, native trigger).** A `PredictiveBackHandler` maps system
  back-swipe progress onto the same `exitProgress`, so the OS edge-swipe and the in-content drag-down
  produce one identical exit. Recommended but severable: if it complicates the hand-off, ship
  drag-down → `onBack()` first and add predictive back as a follow-up task in this same pillar.
- **Reduced motion** (`LocalReducedMotion`): skip the rubber-band tracking; cross a small threshold →
  short fade-out + back. No scale/translate choreography.

### Pillar B — Drag-up page grid

- Upward cross-axis drag drives a `gridProgress` (`Animatable`, 0..1) that expands the existing
  `PageSelector` grid as a bottom sheet tracking the finger; release past threshold snaps expanded,
  else collapses (`resolveDismiss`'s sibling `resolveGrid`, also pure ⇒ tested).
- `PageSelector` already has the expanded `LazyVerticalGrid` of lazily-decoded thumbnails; today it
  toggles on a **local** `rememberSaveable` `expanded` boolean via the `GridView` icon (`PageSelector.kt:75`).
  This pillar makes that boolean **externally driveable**: add an optional `expanded` / `onExpandedChange`
  (or an `expandFraction`) so the gesture and the icon both drive the same sheet, threaded through the
  per-mode pagers that render it (`SinglePager` and the Spread / ContinuousHorizontal pagers). Keep an
  internal default so the **un-threaded webtoon path is unaffected** and keeps its icon-driven grid.
  Tap-a-thumbnail-to-seek + collapse is unchanged.
- The grid is chrome: a drag-up reveals chrome (`chromeVisible = true`) as it expands, so the glass
  surface and grid arrive together. Collapse via downward drag, back, or tapping outside. **Suspend the
  3-second chrome auto-hide while the grid (or the page-actions sheet) is open** — `LoadedReader` fires
  `ToggleChrome` after a 3s `delay` (`ReaderScreenContent.kt:94`), which would otherwise collapse the
  grid out from under the user.
- Reduced motion: threshold-snap the grid open/closed without finger-tracking.

### Pillar C — Long-press page actions

- Wire telephoto's `onLongClick` in `PageImageSurface` (it already accepts the lambda; only `onClick`
  is passed today). Long-press emits the **page index** up.
- A new `PageActionsSheet` (`ModalBottomSheet`) lists actions for that page. Action availability is a
  pure `pageActions(state, index): List<PageAction>` ⇒ unit-tested:
  - **Share / export page image** — share the page's **full-res** cached `File` from `PageExtractionCache`
    (not the downscaled `PageThumbnailStore`, which is a `THUMB_TARGET_PX` JPEG) via a `FileProvider`
    `content://` URI. The read path usually leaves the page on disk; if the current page isn't in the
    extraction cache yet (or the source streams without persisting), extract on demand before sharing.
  - **Page info** — index, dimensions, source entry name (already known to the engine).
  - **Set as series cover** — point the series cover at this page (reuses the cover-thumbnail path).
    This mutates the repo/DB, so it dispatches a new `ReaderEvent` (e.g. `SetSeriesCover(pageIndex)`)
    through `onEvent` → VM — it is **not** local UI state.
  - **Bookmark page** — present but **stubbed/disabled** with a "soon" affordance; the forward seam for
    Phase 4 metadata + a saved-pages store.
- Sheet **visibility** is local `LoadedReader` UI state (`pageActionsIndex: Int?`), not VM/`ReaderUiState`
  — it's pure presentation, like `PageSelector`'s `expanded`. The **actions themselves** that mutate state
  (set-cover, and bookmark later) go through `onEvent` → VM, per above; only opening/closing the sheet is local.
- **Accessible entry point.** Long-press (telephoto `onLongClick`) is the only way to reach the sheet, and
  it isn't exposed as a semantics action — TalkBack users can't reach it. Also surface page-actions from the
  chrome overflow menu (`ReaderControlSurface.kt:228` already hosts a `DropdownMenu`) so the feature has a
  non-gesture entry point. (Dismiss and grid already keep accessible fallbacks: the back arrow and the grid icon.)
- One small infra addition: a `FileProvider` `<provider>` + `file_paths.xml` for the share action
  (no new Gradle dependency). If we'd rather not add `FileProvider` in this pass, ship the sheet with
  Page info + Set-as-cover and mark Share "soon" alongside Bookmark.

### Data flow summary

```
PageImageSurface (per page)
  ├─ telephoto zoomable(onClick = ToggleChrome, onLongClick = ShowPageActions(index))
  └─ crossAxisDrag  (pointerInput OUTSIDE .zoomable; enabled: pagedMode && zoomFraction==0f)
        │  signed delta / release + long-press index  ▲ callbacks
        ▼  bubble up: ReaderPage → pager content lambda → per-mode pager
SinglePager / SpreadPager / ContinuousHorizontalReader        (NOT webtoon)
  ├─ renders the pager container + its own PageSelector(expanded = …)
        │  ▲ callbacks + expanded re-exposed  (prefer one shared gesture-state holder over 3 lambdas — D15)
        ▼
LoadedReader   (owns exit / grid / sheet state; wraps the active pager container)
  ├─ exitProgress  (down)  ─▶ graphicsLayer(pager container) translate/scale/round + scrim fade ─▶ commit ⇒ onBack()
  ├─ gridProgress  (up)    ─▶ active pager's PageSelector(expanded = …)   (reveals chrome; 3s auto-hide suspended)
  ├─ PredictiveBackHandler ─▶ same exitProgress (native edge-swipe; sole back consumer for the reader)
  └─ pageActionsIndex?     ─▶ PageActionsSheet(index)   (share=full-res / info / set-cover⇒onEvent / bookmark*)
                              └─ also openable from the chrome overflow menu (accessible)
```

## Decisions

Made up front so the build doesn't stall; each row records the rejected alternative. (Locked unless
flagged in Open questions.)

| # | Decision | Chosen | Alternative(s) rejected | Why |
|---|---|---|---|---|
| D1 | First-pass gesture set | Drag-down dismiss + drag-up grid + long-press actions | Also tap-to-turn zones | User chose tap = chrome; the other three are the agreed scope (2026-06-27). |
| D2 | Tap behaviour | Keep **tap = toggle chrome** | Reassign to left/right/center zones | User decision; reassigning tap is a behaviour change deferred behind a future setting. |
| D3 | Webtoon | **No** vertical dismiss/grid gestures in webtoon | Add a top/bottom grabber; repurpose horizontal swipe | Vertical axis is reading + over-pull; horizontal swipe would mis-fire mid-scroll (user decision). |
| D4 | Gesture eligibility | Paged modes **and** `zoomFraction == 0f` only | Always-on cross-axis drag | When zoomed, vertical drag means pan (telephoto owns it); webtoon owns vertical entirely. |
| D5 | Cross-axis detector | **Hand-rolled** `pointerInput` on the page surface, gated on zoom | telephoto `flick-to-dismiss` artifact; a parent `NestedScrollConnection` | No new dependency; symmetric down/up from one detector; integrates predictive-back + shared-element. Nested-scroll can't see a `HorizontalPager`'s cross axis (no vertical scroll events). **Fallback:** adopt `flick-to-dismiss` if telephoto won't yield the vertical drag (see risk note). |
| D6 | Dismiss completion | Commit → existing `onBack()` + `SharedTransitionLayout` settle | Custom exit animation independent of the shared element | Reuses the entry transition in reverse; one source of truth for cover↔reader. |
| D7 | Native back parity | `PredictiveBackHandler` drives the **same** `exitProgress` | Separate animation for system back | One exit, two triggers; avoids a jarring second exit style. Severable to a follow-up if the hand-off is fiddly. |
| D8 | Tap & long-press ownership | telephoto `onClick` / `onLongClick` | A separate `detectTapGestures` overlay | telephoto already owns taps; a second detector would race it. |
| D9 | Page grid gesture target | Reuse `PageSelector` expanded grid, made externally driveable | A new grid surface | The grid already exists, is lazy + memory-bounded ([[page-thumbnails-design]]); only the trigger is new. |
| D10 | Sheet/grid/exit state | Local `LoadedReader` UI state (`rememberSaveable`) | Put it in `ReaderUiState` / VM | Pure presentation, no engine effect — same call as `PageSelector.expanded`. |
| D11 | Page-actions content | Share + Info + Set-cover now; Bookmark stubbed | Ship bookmark fully now | Bookmark needs schema + saved-pages UI — a separate feature; stub keeps the seam visible. |
| D12 | Share mechanism | `FileProvider` over the **full-res** `PageExtractionCache` file (extract on demand if absent) | Re-decode/copy to a temp share dir; share the `PageThumbnailStore` thumbnail | Usually already on disk from the read path; `FileProvider` is the standard share path, no new Gradle dep. The thumbnail is downscaled — never share it. |
| D13 | New dependencies | **None** (default path) | `me.saket.telephoto:flick-to-dismiss` | Compose `pointerInput` + `Animatable` + `PredictiveBackHandler` + Coil cover it. Add the telephoto artifact *only* if D5's fallback is needed. |
| D14 | Page-actions reachability | Long-press **and** a chrome overflow-menu item | Long-press only | telephoto `onLongClick` isn't a semantics action; TalkBack needs a non-gesture path. Dismiss/grid already have accessible fallbacks (back arrow, grid icon). |
| D15 | Cross-axis state plumbing | One shared gesture-state holder scoped to `LoadedReader` | Thread `onCrossAxisDrag` / `onCrossAxisRelease` / `onLongPress` lambdas through every pager signature | Three callbacks, four layers deep, across three modes; a holder keeps the pager signatures clean. |

## Tasks

Built in compilable layers; `assembleDebug` after each, `ktlintCheck` + `test` clean at each phase
boundary, per [[process]]. Pillar C is independent and lands first (lowest risk); A + B share the
detector.

**Phase — gesture core + Pillar C (long-press)**
1. Pure decision functions `resolveDismiss(progress, velocity)` / `resolveGrid(progress, velocity)` and
   `pageActions(state, index)` with models (`PageAction`, sealed). Unit-test (below/above threshold,
   fling, reduced-motion, action availability).
2. `PageImageSurface`: pass telephoto `onLongClick` → bubble `onLongPress(index)`. `LoadedReader`:
   `pageActionsIndex` state + `PageActionsSheet` (`ModalBottomSheet`) rendering `pageActions(...)`. Add a
   chrome overflow-menu item (`ReaderControlSurface`) opening the same sheet for the current page — the
   accessible, non-gesture entry point (D14).
3. Wire actions: **Page info** (from engine page metadata); **Set as series cover** via a new
   `ReaderEvent` → VM (repo write, not local state); **Share** the full-res `PageExtractionCache` file via
   `FileProvider` (+ `file_paths.xml`, manifest `<provider>`; extract on demand if absent); **Bookmark**
   stubbed/disabled. New strings. `assembleDebug`; device-verify long-press doesn't fire mid-pan or
   mid-page-turn.

**Phase — cross-axis detector + Pillar A (dismiss)**
4. Cross-axis `pointerInput` on the page surface, gated `pagedMode && zoomFraction == 0f`, reporting
   signed drag/release up. Validate the claim path vs telephoto on device **before** wiring visuals
   (the D5 risk).
5. `LoadedReader` `exitProgress` `Animatable` → `graphicsLayer` translate/scale/round + scrim fade on
   the pager container; commit → `onBack()`, cancel → spring back; reduced-motion branch. `assembleDebug`.
6. `PredictiveBackHandler` mapping onto `exitProgress` (severable). Device-verify drag-down and
   system back produce the same exit and the shared-element settle lands in the cover.

**Phase — Pillar B (page grid)**
7. Make `PageSelector` expansion externally driveable (`expanded`/`onExpandedChange` or
   `expandFraction`), threaded through the Single / Spread / ContinuousHorizontal pagers with an internal
   default so webtoon is untouched; keep the `GridView` icon driving the same state.
8. Upward branch of the cross-axis detector → `gridProgress` → expand `PageSelector` (reveal chrome,
   suspending the 3s auto-hide while open); downward/back/scrim collapses. Reduced-motion threshold-snap.
   `assembleDebug`.

**Phase — quality**
9. `ktlintFormat` / `ktlintCheck` clean; `test` green; full manual pass on the Tab S11 (see
   Verification). Write `reader-gestures-design.md`; update [[reader-engine-design]] /
   [[reader-immersion-design]] gesture inventory.

## Dependencies

**None** in the default path — all on the classpath:

- Cross-axis drag + animation: Compose `pointerInput`, `Animatable`, `graphicsLayer`.
- Native back parity: `androidx.activity` `PredictiveBackHandler` (already present via activity-compose).
- Zoom gate + tap/long-press: **telephoto** `zoomable` `zoomFraction` / `onClick` / `onLongClick`
  (already in the catalog).
- Page grid: existing `PageSelector` + Coil 3 thumbnails ([[page-thumbnails-design]]).
- Share: framework `FileProvider` (`androidx.core`) — manifest `<provider>` + `file_paths.xml`, no
  Gradle change.

**Conditional:** `me.saket.telephoto:flick-to-dismiss` *only if* D5's fallback is needed — a real
dependency add that would go through [[dependencies]] / the version catalog.

## Open questions

Non-blocking (defaults chosen) but worth confirming on review:

1. **Dismiss feel** — `COMMIT_FRACTION ≈ 0.35`, scale floor `≈ 0.9`, fling threshold. Tunable after
   first device feel.
2. **Predictive back now or follow-up?** Defaulting to *in this pillar*; severable to a fast-follow if
   the shared-element hand-off needs iteration.
3. **Share in the first cut?** Defaulting to *yes* (adds a `FileProvider`). If you'd rather keep this
   pass zero-infra, Share ships "soon" alongside Bookmark and the sheet launches with Info + Set-cover.
4. **Drag-up vs keep the icon only** — defaulting to *both* (gesture + existing `GridView` icon drive
   the same grid). The icon stays regardless for discoverability.

## Verification

- `.\gradlew.bat assembleDebug` after each task; `.\gradlew.bat ktlintCheck` and `.\gradlew.bat test`
  clean at each phase boundary.
- **Unit:** `resolveDismiss` / `resolveGrid` (below / above threshold / fling / reduced-motion);
  `pageActions` (availability incl. bookmark-disabled).
- **Manual (Tab S11), paged modes (Single / Spread / ContinuousHorizontal):**
  1. Drag the page down → it tracks the finger, scales/rounds, scrim fades to reveal the
     library/series beneath; release past threshold → exits and the page settles back into its cover;
     short drag → springs back. Flick down → exits.
  2. System/predictive back-swipe → the **same** exit as drag-down (no second style).
  3. Drag up → the page-grid sheet tracks the finger and expands; while open it **stays** open past 3s
     (auto-hide suspended); tap a far page → seeks + collapses; drag down / back / tap-out → collapses.
  4. Zoom in (pinch) → vertical drag now **pans** (no dismiss/grid); zoom back to fit → gestures
     re-enable. Confirm horizontal swipe still turns pages and over-pull still opens adjacent volumes —
     none of them mis-fire.
  5. Long-press a page → actions sheet for that page; Share exports the **full-res** page image (not a
     thumbnail); Info is correct; Set-as-cover updates the series cover; Bookmark shows disabled/"soon".
     Long-press does **not** fire during a pan or page turn. The chrome overflow menu opens the same sheet
     (TalkBack-reachable).
  6. **Webtoon:** vertical dismiss/grid gestures are absent (scroll + over-pull intact); back arrow /
     predictive back still exits; grid icon still opens the grid; long-press still works.
  7. Reduced motion on → dismiss/grid degrade to threshold + fade (no finger-tracking choreography).
  8. Rotate / split-screen / DeX mid-gesture → no stuck scrim, no leaked exit state, no crash.
