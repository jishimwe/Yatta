---
type: plan
feature: reader-direction-default-promote
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/reader-direction-default-promote
---

# Reader Direction Default Promotion - Plan

## Task board

- [x] `FloatingGlassPill` gains an optional `onLongClick`
- [x] `ReaderEvent.PromoteDirectionToDefault` + `ReaderViewModel` handler
- [x] `ReaderTopBar` long-press wiring
- [x] `LoadedReader` confirmation dialog + chrome/back-gesture guards
- [x] Strings
- [x] `ReaderViewModelTest` coverage

## Context

Issue #32 (settings audit Pass 3, N7): the reader's direction pill (`ReaderTopBar.kt`) only pins
the per-comic rung (rung 1 of the four-rung chain in `ReadingDirectionResolver.kt`) and never
touches the app-wide default (rung 4, `AppSettingsStore.defaultReadingDirection`). Changing what
most comics open as today means a trip to Settings for something noticed mid-page — named first in
the Pass-3 backlog (`docs/project-state-2026-08-10.md`) as the cheapest fix available.

Two designs were possible: every pill tap also writes the default, or a separate "use for all
comics" affordance alongside the existing per-comic-pin tap. The user chose the latter
(2026-08-14) — a plain tap keeps today's behavior unchanged.

Precedent for the exact shape already exists in this codebase: `ReaderEvent.SaveFilterAsDefault` /
`PageFilterSection`'s "Use for all comics" button writes the current on-screen `PageFilterSpec` to
the global `FilterSettingsStore` key, leaving the per-comic entry untouched. The settings-language
docs independently describe N7 the same way ("N7's 'use for all comics' promotion" —
`settings-language-design.md:170`, `settings-language-plan.md:570`). This plan applies that same
shape to `AppSettingsStore.defaultReadingDirection`.

## Scope

**Included:**
- A long-press on the reader top bar's direction pill opens a confirmation dialog ("Use for all
  comics") that writes the current on-screen direction to `AppSettingsStore.defaultReadingDirection`.
- `FloatingGlassPill` gains an optional `onLongClick` parameter (mirrors its existing optional
  `onClick`).
- New `ReaderEvent.PromoteDirectionToDefault`, handled the same way `SaveFilterAsDefault` is — a
  one-shot write, no mutation of `directionOrigin`/`directionPinned`.

**Excluded:**
- Any change to `ReadingDirectionResolver`'s resolution logic — it is correct as-is; this only adds
  a new write path into rung 4.
- Any change to the plain-tap behavior of the pill (still pins the per-comic rung, unchanged).
- A Settings-sheet UI change — it already has this control (`SettingsSheetContent.kt`); unaffected.
- Placing this control in `ReaderDisplayPanelContent` — that panel deliberately excludes direction
  to avoid duplicating the pill (its own KDoc); the new affordance belongs on the pill it promotes,
  not a second surface.

## Approach

Long-press rather than a second inline button: the direction pill is a compact 44dp floating pill
with no room for a paired button the way `PageFilterSection`'s two-button row has. A confirmation
dialog (reusing `YattaDialog`, the same primitive `ReaderScreenContent.kt` already uses for the
volume-switch prompt) makes the otherwise-invisible long-press legible before it commits — unlike
`SaveFilterAsDefault`'s button, which is already self-labeled inline and needs no extra
confirmation. This directly satisfies the issue's caution ("must write the default rung, not
silently pin the current comic"): the write only happens after the user reads and confirms an
explicit "use for all comics" action, and it never touches `directionOrigin`/`directionPinned`.

## Tasks

1. **`FloatingGlassPill`** (`ui/designsystem/FloatingGlass.kt`): add an optional
   `onLongClick: (() -> Unit)? = null` param; swap `Modifier.clickable` for
   `Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)` when
   `onClick != null` — unchanged behavior for every existing call site, since `onLongClick`
   defaults to null.
2. **`ReaderUiState.kt`**: add `data object PromoteDirectionToDefault : ReaderEvent` (KDoc mirrors
   `SaveFilterAsDefault`'s).
3. **`ReaderViewModel.kt`**: add `promoteDirectionToDefault()` — reads `state.direction` off the
   current `Loaded` state, calls `appSettingsStore.setDefaultReadingDirection(it)`; wire into
   `onEvent`'s `when`.
4. **`ReaderTopBar.kt`**: direction pill's `onLongClick` calls a new `onPromptDirectionDefault: () -> Unit`
   param threaded down from `LoadedReader` (same shape as `onOpenDisplay`).
5. **`ReaderScreenContent.kt`** (`LoadedReader`): `var showDirectionDefaultPrompt by remember { mutableStateOf(false) }`;
   render a `YattaDialog` when true — title/body naming the current direction, `confirmLabel`
   "Use for all comics" dispatches `PromoteDirectionToDefault` and closes; `dismissLabel` "Cancel"
   just closes. Add `showDirectionDefaultPrompt` to the chrome-auto-hide `LaunchedEffect` key list
   and its guard condition, and to the `PredictiveBackHandler` `enabled` guard — the same treatment
   `showComicInfo`/`pendingVolumeSwitch` already get, so the prompt suspends the 3s auto-hide and
   owns the back gesture like every other reader overlay.
6. **Strings** (`strings.xml`): `reader_direction_default_title` ("Use %1$s for all comics?"),
   `reader_direction_default_body` (states scope: new default for comics with no series/file
   direction; comics already pinned individually are unaffected), `reader_direction_default_confirm`
   ("Use for all comics"), `reader_direction_default_cancel` ("Cancel"). Reuse existing
   `reader_direction_ltr_name`/`_rtl_name` for `%1$s`.
7. **Tests** (`ReaderViewModelTest.kt`): a test coVerifying `appSettingsStore.setDefaultReadingDirection(...)`
   fires on `PromoteDirectionToDefault` with the state's current direction, and that it does
   **not** change `directionPinned`/`directionOrigin` (a subsequent `persistSettings()` call still
   reflects whatever pin state existed before the promotion). No golden/UI-test harness currently
   covers `ReaderTopBar` or the volume-switch dialog it mirrors, so this stays VM-level, matching
   that precedent.

## Verification

- `assembleDebug` succeeds after each task
- `test` passes all tests, including the new `ReaderViewModelTest` cases
- Manual: long-press the direction pill mid-read, confirm the dialog, then open a different,
  never-opened comic with no series/ComicInfo direction — it now opens in the promoted direction.
  Confirm a comic with its own per-comic pin is unaffected.
