---
type: design
feature: polish-14-library-search
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-14-library-search
  - polish-backlog
---

# Library Search — Glass Morph — Design

## Overview

Library search is off Material chrome. The old ad-hoc translucent circle + `DockedSearchBar` pair
is gone; the resting top cluster (search, manage-libraries, rescan, add) now speaks the app's
`FloatingGlass` language, and the active state is a full-width `FloatingGlassSearchField` with a
live match-count chip and a clear (×) button. The two states share one `AnimatedContent` slot in a
new `ui/library/LibraryTopBar.kt`, extracted out of the oversized `LibraryScreenContent.kt`.

The `sharedBounds` "pill physically stretches into the field" stretch goal was **not** built — the
plan's own sequencing explicitly allowed shipping the `AnimatedContent` cross-fade alone if the
morph fought the shared root `SharedTransitionLayout` scope, since the cross-fade is also the
required reduced-motion path. That's what shipped.

## What was built

- `ui/designsystem/FloatingGlass.kt` — new `FloatingGlassSearchField(state: TextFieldState,
  onSearch, focusRequester, matchCount: Int?, modifier, hazeState)`. 44dp pill built on the shared
  `floatingGlassSurface()` helper (flat translucent fill when `hazeState = null`, as on the
  library). Leading search glyph tints to accent on focus; `BasicTextField(state = ...)` with an
  inline placeholder decorator; accent match-count chip (plural string, `clearAndSetSemantics`)
  shown only while non-blank with a known count; trailing clear (×) `IconButton` enabled only while
  non-empty. Two new `@Preview`s (resting pill row, active field with a seeded count).
- `ui/library/LibraryTopBar.kt` (new) — one `AnimatedContent(targetState = searchActive)` whose two
  branches are the resting `RestingCluster` (labelled `FloatingGlassPill` search trigger +
  `FloatingGlassCircle` manage-libraries/rescan + the accent `FloatingActionButton` for Add) and the
  active `FloatingGlassSearchField`. `BackHandler(enabled = searchActive)` closes search first.
  Reduced motion collapses the cross-fade to `snap()`.
- `ui/library/LibraryScreenContent.kt` — `TopOverlay` deleted; one hoisted `LibraryTopBar` call at
  the outer `Box` level gated `uiState !is Loading`, feeding `matchCount` (Loaded-only,
  `series.size` while the query is non-blank) and `onManageLibraries` (null unless Loaded). The
  `DockedSearchBar` import and the file's last `@OptIn(ExperimentalMaterial3Api::class)` are gone.
- `strings.xml` — `library_search_clear_desc`, `library_search_match_count` plural.
- `docs/comic-reader-android-plan.md` §12 — backlog entry added (now flagged shipped).

## Design decisions

- **`TextFieldState`, not a hoisted `String`.** The first on-device pass surfaced character
  scrambling under fast typing ("dude" → "duud") — the classic desync where a `String` hoisted
  through an async `StateFlow` (here, the VM's `searchQuery` → `combine` → Room's
  `searchAllSeries(q)`) lags keystrokes by frames and the cursor collapses to 0. Fixed by owning the
  edit buffer locally via the `BasicTextField(state = ...)` overload; the query is pushed one-way to
  the VM through `snapshotFlow { state.text }`, and `matchCount` stays async (a frame-late chip is
  invisible, unlike a frame-late character).
- **Cross-fade over shared-bounds morph.** Per the plan's own fallback: build the cross-fade first,
  confirm the full flow end-to-end, then layer `sharedBounds` on top only if it doesn't fight the
  reused root `SharedTransitionLayout` scope. It was never layered on — the cross-fade alone already
  retires the stock bar, fixes the material, and doubles as the reduced-motion path, so there was no
  remaining need to chase the stretch animation. Kept as a documented future enhancement, not a gap.
- **One hoisted `LibraryTopBar` call, not per-branch.** The old `TopOverlay` was invoked separately
  in `LibraryScreenContent`'s Empty and Loaded arms. A single call site at the `Box` level gives the
  `AnimatedContent` a stable anchor across the Empty↔Loaded swap and removes the duplication.

## Verification

- `assembleDebug`, `ktlintCheck`, `test` all green.
- **On-device (2026-07-18):** manually verified — tap search morphs the cluster into the full-width
  field with the keyboard focused; typing filters the grid live with the count chip updating; clear
  (×) empties the query and keeps focus; `ImeAction.Search` dismisses the keyboard without losing
  results; system back closes search before leaving the screen; the flat-glass fill matches the rest
  of the chrome; search works from the Empty state.