---
type: plan
feature: anchored-modals
status: planned
tags:
  - type/plan
  - status/planned
  - feature/anchored-modals
---

# Anchored Modals — Plan

> One of three plans from the post-implementation content review of [[unified-modals-design]].
> Siblings: [[polish-18-modal-content-plan]] (contents) and [[match-review-diff-plan]] (data reuse).
> This plan changes **where a modal appears and how it arrives** — one shell change every modal
> inherits. Independent of both siblings; can land before or after either.
> Review artifact: https://claude.ai/code/artifact/3b154840-f1ce-450f-abbc-1f9dcd5b69e2

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [ ] `AnchoredGlassSheet` container-transform primitive extracted from the existing anchored path
- [ ] Anchor registry / `Modifier.modalAnchor(key)` coverage audited across call sites
- [ ] Object sheets (ComicSheet, SeriesSheet) migrated onto the primitive
- [ ] Task panels migrated
- [ ] Goldens re-recorded in CI for every migrated surface

## Context

[[unified-modals-design]] moved every modal in-window so it could carry real Haze blur — the reader's
proven chrome recipe generalised (D1). It kept the *geometry* of the platform `ModalBottomSheet` it
replaced: bottom-anchored, window-edge, one fixed width.

That geometry has four defects, and they share one root cause — the panel is positioned relative to
the **window** rather than to the **object it is about**:

- **`GlassSheet.kt:129` pins every sheet to `fillMaxWidth(0.6f)`.** Every modal, every device, every
  window size. On a phone that is a ~250 dp column holding a two-column edit form; on a 12" tablet in
  landscape it is a ~900 dp slab of mostly empty glass. Nothing sizes to content or window class.
- **Bottom-anchoring is a phone idiom** on a **tablet-first** product (CLAUDE.md). In landscape it
  strands content in a letterbox and leaves most of the screen inert.
- **Sheets have exit motion but no entry motion.** `GlassModalHost` renders `controller.sheet?.invoke()`
  directly — the sheet pops into composition fully formed. Drag-dismiss and predictive back are
  carefully animated; arriving is a hard cut, in an app that just shipped a six-rule motion grammar
  ([[motion-grounding-design]]).
- **The controller has slots, not a stack.** `controller.sheet?.invoke()` and `controller.dialog?.invoke()`
  both render, so `ManageLibrariesSheet` → remove puts a `GlassDialog` over an open `GlassSheet`: two
  scrims compounding, and two `PredictiveBackHandler(enabled = true)` registered at once with
  registration order deciding which Back resolves.

Every modal in the app has an identifiable origin — a cover, a list row, a chrome button, a point on a
page. None of them use it. Anchoring discards none of that context, and it dissolves the first three
defects rather than fixing them individually.

## Scope

**Included:**

- An anchor contract: `Modifier.modalAnchor()` reporting `boundsInWindow()`, captured at press time and
  carried on `GlassModalController`.
- A **pure** placement function: anchor rect + content size + window size → resting rect + transform
  origin.
- Anchored presentation in `GlassSheet`, with origin-anchored scale motion and a direction-agnostic
  collapse-to-anchor dismiss.
- A compact-width fallback to today's edge sheet.
- A real modal **stack** in `GlassModalController`, so only the topmost entry draws a scrim and enables
  its back handler.
- Migration of all six modals' entry points to report an anchor.

**Excluded:**

- **Modal contents.** Every content change is [[polish-18-modal-content-plan]]. The one deliberate
  overlap is sizing: that plan makes the match sheet's *height* content-driven (correct regardless of
  placement); this plan owns *width* and *position*.
- **Side-anchored / list-detail presentation at expanded width.** Genuinely attractive for a tablet, but
  it belongs with Phase 4 Pillar B, whose plan is already known-stale against the current nav model
  (see [[window-adaptivity-plan]]). Anchoring is a prerequisite for it, not a substitute.
- **Deleting `GlassDialog`.** The stack fix makes dialog-over-sheet correct; [[polish-18-modal-content-plan]]
  task 23 separately removes its only caller. The component stays.

## Approach

**Placement is pure and lives apart from the composable.** The single highest-value structural choice
here: `AnchoredPlacement.solve(anchor, contentSize, windowSize, insets)` is ordinary Kotlin returning a
resting rect and a transform origin. Nothing about the current sheet is unit-testable; this makes the
part most likely to be wrong on a real device the part covered by tests.

**The pressed object does not move.** The panel's own cover slot lands where the pressed cover already
was, so the panel assembles *around* the object rather than displacing it. This is what makes it read
as anchored rather than as a popover that happens to be nearby, and it is why no caret or tether
graphic is needed — the connection is intrinsic.

**Align, flip, clamp — in that order.** Align the panel to the anchor's leading edge; if it overflows
the bottom, flip so the panel's bottom aligns with the anchor's bottom; clamp horizontally into the
window with a 16 dp margin. If the anchor is missing or off-screen, **centre** — never fall back to the
bottom edge, which would read as a different component appearing.

**Scale from the anchor, not translate from the edge.** `transformOrigin` is the anchor's centre in
panel-local coordinates. This is `Motion.spatialRect` doing what it was written for, and it supplies
the entry motion the shell currently lacks.

**Optional anchor, so migration is incremental.** `GlassSheet` gains `anchor: Rect? = null`; a null
anchor is exactly today's behaviour. Every existing caller keeps working untouched, and entry points
learn to report bounds one at a time.

**Drop the black scrim on anchored panels.** Focus comes from the blur the host is already computing.
A 50% wash asserts the whole screen is blocked, which contradicts the stated reason for going in-window
in the first place — that the content behind stays visible.

## Tasks

### Stage 0 — The pure core *(no UI change)*

1. `ui/designsystem/AnchoredPlacement.kt` — a pure `solve()` plus the `ModalAnchor` value type. No
   Compose imports beyond geometry primitives.
2. Unit-test the matrix: anchor centre / each edge / each corner; anchor larger than the panel; anchor
   partly off-screen; anchor absent; window narrower than the panel's minimum. Assert resting rect,
   flip decision, clamp decision, and transform origin.

### Stage 1 — The stack fix *(independently shippable, fixes a live defect)*

3. Replace `GlassModalController`'s sheet/dialog slots with an ordered stack. Only the topmost entry
   draws a scrim and enables its `PredictiveBackHandler`; `hideFromAccessibility` continues to apply to
   the content behind the whole stack.
4. Unit-test the controller state machine (push / dismiss / dismiss-topmost / clear).

### Stage 2 — Anchor plumbing

5. `Modifier.modalAnchor(key)` — reports `boundsInWindow()` via `onGloballyPositioned` into the
   controller, keyed so a recomposed list row updates rather than duplicates.
6. `GlassModalController.show(anchor: ModalAnchor?)`; `YattaBottomSheet` / `YattaActionSheet` /
   `GlassSheet` thread it through, defaulting to null.

### Stage 3 — Anchored presentation

7. `GlassSheet` renders at the solved rect when an anchor is present: content-sized, width capped at
   **420 dp**, height capped at **70% of the window** with internal scroll. The `fillMaxWidth(0.6f)`
   pin is deleted, not re-tuned.
8. Entry/exit motion: scale from the solved transform origin using `Motion.spatialRect`, degrading to a
   fade under `LocalReducedMotion` (rule 6).
9. Dismiss: drag in **any** direction maps to collapse progress toward the anchor — the existing
   downward-only `SheetDismissState` stops meaning anything once the panel is not at the bottom.
   Predictive back drives the same progress, so back, drag, and tap-outside run one reversal.
10. Compact-width fallback: below the `WindowWidthSizeClass.Compact` boundary, ignore the anchor and
    present today's edge sheet, which is the honest idiom at phone width.
11. Anchored panels draw no scrim; edge sheets keep theirs.

### Stage 4 — Migrate the entry points

12. Series-detail volume long-press → `ComicSheet` anchored to the pressed cover *(the reference case;
    verify on device before migrating the rest)*.
13. Library series long-press → the series sheet, anchored to the pressed card.
14. Reader long-press → `PageActionsSheet` anchored to the **touch point**; chrome overflow → anchored
    to its button.
15. Reader "Comic info…" → `ComicSheet` anchored to the row that spawned it (chained anchoring, which
    is also what makes stage 1's stack visible as a feature rather than a bug fix).
16. Top cluster → `ManageLibrariesSheet` anchored to the manage button.
17. Series detail → `MetadataMatchSheetContent` anchored to the "Find metadata" control.

## Open questions

- **Stale anchor rects.** The library scrolls, rotates, and resizes underneath an open panel. Freeze the
  content behind while a panel is open, or re-report bounds and let the panel follow? Freezing is
  simpler and probably correct, but it is a real interaction decision, not an implementation detail —
  and it interacts with Phase 4's resize survival.
- **IME and the anchoring metaphor.** A bottom sheet rides the keyboard trivially. An anchored panel
  containing a text field (the match search, the edit form) may have to detach from its anchor when the
  IME opens. That is the one place the metaphor has to break, and it needs a decided behaviour rather
  than whatever `imePadding()` happens to do.
- **Width cap.** 420 dp is proposed from the comic sheet's content (a two-column edit row plus a 72 dp
  cover). Worth a device check before it becomes a constant.
- **Accessibility association.** The panel should be announced as attached to its anchor, not as an
  unrelated region that appeared. `hideFromAccessibility` on the content behind exists; the association
  does not, and Compose offers no direct affordance for it.

## Verification

- `assembleDebug`, `test`, `ktlintCheck` pass after each stage.
- `AnchoredPlacementTest` covers the full matrix in stage 0; `GlassModalControllerTest` covers the stack.
- **Manual, on the tablet** — this plan is mostly on-device behaviour and is explicitly **not done**
  until the following are checked, in both orientations:
  - Long-press a cover in the top-left, bottom-right, and dead centre of the grid: the panel aligns,
    flips, and clamps respectively, and in every case grows visibly *out of the pressed cover*.
  - The pressed cover does not move.
  - Scroll the grid with a panel open — confirm the decided behaviour from Open questions.
  - Rotate with a panel open; resize in split-screen (Phase 4 Task 0 shipped `configChanges` survival —
    confirm the panel survives with it).
  - Open the edit form and raise the keyboard; open the match search and type.
  - Manage libraries → remove: one scrim, and Back resolves to the confirm, not the sheet beneath.
  - Drag a panel in four directions; cancel and commit a predictive back.
  - Repeat on a phone-width window and confirm the edge-sheet fallback is unchanged from today.
  - Re-run the whole list with reduced motion and high contrast enabled.
