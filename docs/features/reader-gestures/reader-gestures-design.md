---
type: design
feature: reader-gestures
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/reader-gestures
---

# Reader Gestures — Design

Implemented 2026-06-27. Three gesture pillars layered on top of the existing telephoto zoom surface
without disturbing paging, pinch-zoom, boundary over-pull, or chrome toggle.

## What shipped

### Pillar A — Drag-down-to-dismiss

A downward drag from anywhere on a page pulls the reader away with a rubber-band visual: the content
scales to 92 % and translates down at 40 % of the drag distance, corners round to 24 dp. Releasing
above 35 % or flinging ≥ 1500 px/s commits the dismiss; spring-back otherwise. The same `exitProgress`
Animatable also drives the `PredictiveBackHandler` system edge-swipe, so both triggers share one
visual.

### Pillar B — Drag-up to expand the page grid

An upward drag from anywhere on a page opens the `PageSelector` bottom grid. Releasing above 25 % or
flinging up ≥ 1500 px/s commits the expansion. The chrome auto-hide timer is suspended while the grid
is open.

### Pillar C — Long-press page-actions sheet

Long-pressing any page opens a `ModalBottomSheet` with four actions:
- **Share** — exports the full-resolution page image via `FileProvider` and `Intent.ACTION_SEND`.
- **Page info** — shows page number / total page count (display only, no edit).
- **Set as cover** — dispatches `ReaderEvent.SetCoverFromPage`; the VM regenerates the cover thumbnail
  via `CoverThumbnailExtractor` (now parameterised by `pageIndex`) and persists it.
- **Bookmark** — always disabled; forward seam for the metadata editor in Phase 5d.

The same sheet is reachable from the chrome overflow menu ("Page actions" item, hidden in Webtoon mode).

## Architecture

### `ReaderGestureState` + `LocalReaderGestureState`

A single `CompositionLocal` carrying `ReaderGestureState` threads the gesture contract from
`LoadedReader` to `PageImageSurface` without threading 4+ callbacks through 3 pager modes. The state
holds:
- `exitProgress: Animatable<Float>` (0 → 1, dismiss)
- `gridProgress: Animatable<Float>` (0 → 1, grid expand)
- `pageActionsIndex: MutableState<Int?>` (long-press target)
- `onDismiss` / `onGridExpand` var callbacks set by `LoadedReader`
- `onRelease(velocityY)` — resolves which pillar commits after a drag

`isPagedMode` gates pillar A and B; Webtoon only gets the long-press sheet.

### Cross-axis gesture detector (`ReaderPage.kt`)

`detectCrossAxisGesture` runs in a `pointerInput` modifier placed **before** `.zoomable()` in the
modifier chain and uses `PointerEventPass.Initial` to pre-empt telephoto's Main-pass transform
detector. Rules:
- Horizontal slop exceeded → bail out, let the pager handle it
- Multi-touch (pinch) → abort gesture, let telephoto handle zoom
- `enabled()` false at DOWN time (already zoomed in) → skip entirely
- `enabled()` false after slop exceeded (zoomed in between DOWN and slop) → abort silently

### Gesture arbitration

| Condition | Behaviour |
|---|---|
| `zoomFraction != 0` | Cross-axis detector disabled; telephoto owns all touch |
| Webtoon mode | `isPagedMode = false`; no dismiss or grid gestures |
| Grid or sheet open | `PredictiveBackHandler` disabled; system back dismisses UI layers |
| Drag down + drag up | Mutually exclusive — starting one snaps the other to 0 |

### `PageSelector` external control

`PageSelector` gained optional `expanded: Boolean?` / `onExpandedChange: ((Boolean) -> Unit)?`
parameters. `null` values keep the original self-contained `rememberSaveable` state (Webtoon
path unchanged). Paged modes pass `gridExpanded` / `onGridExpandedChange` from `LoadedReader`.

### FileProvider setup

`AndroidManifest.xml` registers `${applicationId}.fileprovider` with
`@xml/file_paths` caching under `cache/pages/`. No new Gradle dependency; `androidx.core` was
already on the classpath.

### `CoverThumbnailExtractor` generalisation

`extractTo(…, pageIndex: Int = 0)` — default 0 preserves all existing call sites. The VM's
`setCoverFromPage` passes the long-pressed page index; scan still passes 0.

## Pure decision layer (`GestureDecisions.kt`)

No Android/Compose imports — fully unit-testable:
- `DISMISS_COMMIT_FRACTION = 0.35f`, `GRID_COMMIT_FRACTION = 0.25f`
- `resolveDismiss(progress, velocityPx, flingThreshold)` / `resolveGrid(…)`
- `PageAction` sealed interface + `pageActions(pageIndex)` factory
- `PageActionItem(action, enabled)` — Bookmark always `enabled = false`

## Files changed

| File | Change |
|---|---|
| `ui/reader/GestureDecisions.kt` | **new** — pure decision functions + PageAction model |
| `ui/reader/ReaderGestureState.kt` | **new** — Animatables, callbacks, `onRelease` |
| `ui/reader/PageActionsSheet.kt` | **new** — ModalBottomSheet with 4 actions |
| `res/xml/file_paths.xml` | **new** — FileProvider cache path |
| `ui/reader/ReaderPage.kt` | Cross-axis `pointerInput` + `onLongClick` wired |
| `ui/reader/ReaderScreenContent.kt` | `LoadedReader` rewritten: gesture state, graphicsLayer, PredictiveBackHandler, CompositionLocalProvider |
| `ui/reader/ReaderControlSurface.kt` | "Page actions" overflow menu item |
| `ui/reader/PageSelector.kt` | Optional external `expanded`/`onExpandedChange` params |
| `ui/reader/SinglePager.kt` | `gridExpanded`/`onGridExpandedChange` threaded through Single/Spread/ContinuousHorizontal |
| `ui/reader/ReaderViewModel.kt` | `pageFileForShare`, `setCoverFromPage`, `currentComicDbId` tracking |
| `ui/reader/ReaderUiState.kt` | `SetCoverFromPage` event |
| `data/scan/CoverThumbnailExtractor.kt` | `pageIndex` parameter |
| `AndroidManifest.xml` | FileProvider declaration |
| `res/values/strings.xml` | Page-actions strings |
