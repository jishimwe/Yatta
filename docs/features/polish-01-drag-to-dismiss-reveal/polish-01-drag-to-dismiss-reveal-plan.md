---
type: plan
feature: polish-01-drag-to-dismiss-reveal
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-01-drag-to-dismiss-reveal
  - polish-backlog
---

# Polish 01 — Drag-to-Dismiss Reveal - Plan

> Polish backlog item (§12 → Reader). Captured 2026-06-28 during the reader-gestures work.
>
> **✅ Resolved 2026-07-17, as a byproduct of the motion-grounding pass (commit `460e824`,
> [[motion-grounding-design]]), not a dedicated implementation session.** `YattaNavHost.kt` no longer
> has a sibling `READER` `composable` destination — the reader is presented as an `AnimatedContent`
> overlay (`activeReaderInput`) inside the same root `SharedTransitionLayout` as the library/series
> `NavHost`, i.e. exactly **Option A** recommended below. The library/series screen underneath stays
> composed the whole time. `ReaderScreenContent.kt`'s outer `Box` now `drawBehind { drawRect(Color
> .Black.copy(alpha = 1f - gestureState.exitProgress)) }` around the page surface's drag
> `graphicsLayer` — as `exitProgress` rises (drag or predictive back), the black backdrop fades out
> and the real library/series screen composed beneath shows through, replacing the abandoned
> surface-toned/lifted-card stand-in (confirmed gone from the codebase). Code-confirmed; the
> per-window-config manual sweep (Task 5) has not been separately re-run against this specific
> checklist, but the underlying mechanism is the same one already shipped and used app-wide for every
> route/overlay transition.

## Context

The drag-down-to-dismiss gesture shipped in the reader-gestures pass ([[reader-gestures-design]]):
the page translates/scales down via `graphicsLayer` and a `PredictiveBackHandler` while you drag,
then pops on release. The problem is **what's behind the receding page**: a black void.

The cause is structural. `YattaNavHost` (`ui/navigation/YattaNavHost.kt`) is a flat `NavHost`
with `LIBRARY`, `SERIES`, and `READER` as **sibling `composable` destinations**. When the reader
is on top, the library/series destination it came from is **no longer composed** — Navigation
Compose tears the previous destination down — so there is nothing real to reveal under the drag.

A stop-gap was tried (2026-06-28): a surface-toned backdrop + a "lifted-card" stand-in painted
behind the page. On device it does **not** read well — it looks like a fake card, not the library
you came from. The real fix needs the **actual library composed beneath the reader** during the
drag, which is a navigation-structure change, not a gesture change.

This is why the item is deferred to the Phase 4 navigation / adaptivity rework
([[window-adaptivity-plan]]): that phase already restructures navigation for the
`ListDetailPaneScaffold` two-pane and resize survival, which is the natural moment to also make the
reader an overlay over a still-composed library.

## Scope

**Included:**
- Restructure navigation so the source surface (library grid or series detail) **stays composed**
  while the reader is presented, so the existing drag-down `graphicsLayer` translation reveals the
  real content beneath.
- Remove the abandoned surface-toned backdrop / lifted-card stand-in.
- Preserve everything the reader-gestures pass already does: the drag mechanics, the
  `SharedTransitionLayout` cover→page shared element, `PredictiveBackHandler`, and the
  `ImmersiveReaderEffect` bar restore on exit.

**Excluded:**
- The drag gesture mechanics themselves (already shipped — unchanged).
- A full Navigation 3 migration unless option B below is explicitly chosen.
- Any reader rendering / decode change.

## Approach

The reader-gestures design already produces the visual motion; what's missing is a live surface
beneath it. Two routes:

**Option A — Reader as an overlay within the library composition (recommended).**
Instead of a sibling `READER` `NavHost` destination, present the reader as a full-screen overlay
layered **above** the currently-composed library/series content (the standard photo-viewer
pattern — Coil/Telephoto galleries, Google Photos). Reader visibility becomes hoisted state at the
navigation level (e.g. an `AnimatedContent`/`Box` slot inside the existing `SharedTransitionLayout`
at the `YattaNavHost` root). Because the library remains composed below, the drag's translation
reveals it directly.
- *Pro:* solves the in-content drag (the actual ask); the shared element keeps working since the
  overlay lives inside the same `SharedTransitionLayout`; pairs naturally with the Phase 4
  list-detail scaffold (the detail pane stays put).
- *Con:* the reader leaves the back-stack model, so its own visible/dismiss state and
  predictive-back must be managed explicitly (it already owns a `PredictiveBackHandler`, so this is
  incremental).

**Option B — Navigation 3 / `NavDisplay` predictive-back rendering.**
Nav3 can compose the previous back-stack entry beneath the top one during a predictive-back
gesture.
- *Pro:* "reveal previous screen" is a first-class capability.
- *Con:* it only covers the **system edge-swipe back**, *not* the in-content drag-down this item is
  about, so it does **not** by itself fix the reported problem; and it's a larger migration. Listed
  only for completeness.

**Recommendation:** Option A, folded into (or taken immediately after) the Phase 4 nav rework so the
two navigation restructures happen once.

## Tasks

1. Lock the approach (recommend A) as part of the Phase 4 navigation design.
2. Restructure `YattaNavHost` so the active library/series surface stays composed while the reader
   is shown — reader presented as an overlay slot inside the root `SharedTransitionLayout`, with
   hoisted visible/dismiss state, rather than a sibling `composable` route.
3. Wire the existing drag-down `graphicsLayer` offset/scale (from `ReaderGestureState` /
   reader-gestures) to reveal the live surface beneath; delete the surface-toned backdrop /
   lifted-card stand-in.
4. Verify the shared-element cover→reader transition, `PredictiveBackHandler`, and immersive-bar
   restore all still work through the new structure.
5. On-device check across the Tab S11 window configs (portrait/landscape/split/DeX), since the
   surface beneath now varies (full grid vs two-pane detail).

## Dependencies

- **Phase 4** [[window-adaptivity-plan]] — this builds on (or lands with) that nav restructure.
  No new libraries unless Option B is chosen (Navigation 3 artifacts), which is not recommended.

## Open questions

- Confirm Option A (overlay) over Option B (Nav3) — recommended A.
- Ship as part of the Phase 4 nav rework, or as a follow-on immediately after? (Recommend folding in,
  to restructure navigation only once.)

## Verification

- `assembleDebug` succeeds; `test` passes.
- Manual on device: drag the reader page down — the **actual library/series surface** is revealed
  behind it (no black void, no fake card), and release either dismisses to it or snaps back.
- Manual: the cover→reader shared-element transition, system back-swipe, and immersive bar restore
  all still behave as before.
