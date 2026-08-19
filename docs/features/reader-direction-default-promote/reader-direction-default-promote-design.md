---
type: design
feature: reader-direction-default-promote
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-direction-default-promote
---

# Reader Direction Default Promotion — Design

Closes **#32** (N7, settings audit Pass 3) — "the cheapest fix on this page for the most-repeated
annoyance." The reader's direction pill only ever pinned the per-comic rung; changing what a mostly-
manhwa library opens as by default meant a trip into Settings. Built exactly to the plan drafted
2026-08-14 (`reader-direction-default-promote-plan.md`), which had already settled the design
question — long-press, not a second inline button, and a confirmation dialog before it commits.

## What was built

**`FloatingGlassPill`** (`ui/designsystem/FloatingGlass.kt`) gained an optional `onLongClick`
parameter. The modifier chain now uses `combinedClickable` instead of `clickable` whenever `onClick`
is set — behaviourally identical for the many pills that never pass `onLongClick` (it defaults to
`null`), so every existing call site is unaffected.

**`ReaderEvent.PromoteDirectionToDefault`** — a new one-shot event, and
`ReaderViewModel.promoteDirectionToDefault()` reads the current `Loaded` state's `direction` and
calls `appSettingsStore.setDefaultReadingDirection(it)`. It never touches `directionOrigin` or calls
`persistSettings()` — mirrors `saveFilterAsDefault()`'s shape exactly, which is the existing
precedent for "write the current on-screen value to the global key, leave the per-comic entry
alone."

**`ReaderTopBar`**'s direction pill now sets `onLongClick`, which calls a new
`onPromptDirectionDefault: () -> Unit` callback threaded down from `LoadedReader`
(`ReaderScreenContent.kt`) — the same shape as the existing `onOpenDisplay` callback. A plain tap is
unchanged: it still only pins this comic (rung 1).

**The confirmation dialog** — `showDirectionDefaultPrompt` in `LoadedReader`, rendered as a
`YattaDialog` (the same primitive backing the volume-switch prompt): title names the current
direction ("Use Right to left for all comics?"), body states the scope (comics with no series/file
direction of their own; already-pinned comics are unaffected), confirm dispatches
`PromoteDirectionToDefault` and closes, cancel just closes. It joins the chrome-auto-hide
`LaunchedEffect`'s guard list and the `PredictiveBackHandler`'s `enabled` guard, the same treatment
`showComicInfo`/`showReportProblem`/`pendingVolumeSwitch` already get.

## Design decisions

Everything of substance here was decided in the 2026-08-14 plan, not this pass — this section
records what that plan chose and why, since the design doc is the durable record.

**Long-press, not a second button.** The direction pill is a compact 44dp floating pill with no room
for a paired button the way the page-filter section's two-button row has.

**A confirmation dialog, unlike `SaveFilterAsDefault`'s button.** The filter default's "Use for all
comics" button is already self-labeled inline and needs no extra confirmation; a long-press is
invisible until it fires, so this one gets a beat to read before it commits. This is also how the
issue's caution — "must write the default rung, not silently pin the current comic" — gets satisfied
structurally: the write only happens after an explicit, named confirmation, and it never touches
`directionOrigin`/`directionPinned`.

**No dedicated UI test.** No golden/UI-test harness currently covers `ReaderTopBar` or the
volume-switch dialog it mirrors, so this stays `ReaderViewModelTest`-level, matching that existing
gap rather than introducing a one-off harness for it.

## Known gaps

- **No device verification.** Long-press gestures and dialog placement over the reader's floating
  chrome are exactly the kind of thing that reads fine statically and surprises on a real touchscreen
  (see the crash-visibility and comic-sheet history of tablet-only defects in this codebase). Tracked
  as [#60](https://github.com/jishimwe/Yatta/issues/60) (`needs-device`).
