---
type: plan
feature: polish-11-cover-long-press-actions
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-11-cover-long-press-actions
  - polish-backlog
---

# Cover Long-Press Actions — Plan

> Polish backlog (§12 → Library & series): "Cover long press for options — give library/series covers
> a long-press action sheet, mirroring the reader's existing `PageActionsSheet` pattern (Share / Info /
> Set as cover / Bookmark) — likely surfacing per-comic or per-series actions (e.g. mark as read,
> remove from library)." *(2026-07-01)*

## Context

Covers on the library grid and series-detail grid are tap-only today. The reader already has the exact
pattern this asks for, and it is clean and testable — mirror it rather than invent a new one:

- **`ui/reader/GestureDecisions.kt`** — a **pure** action model: `sealed interface PageAction`,
  `data class PageActionItem(action, enabled)`, and `fun pageActions(pageIndex): List<PageActionItem>`.
  No platform imports, trivially unit-tested.
- **`ui/reader/PageActionsSheet.kt`** — a `ModalBottomSheet` rendering each item as a `SheetAction`
  (`ListItem` row with icon + label + optional trailing/disabled state). Side-effecting actions
  dispatch a `ReaderEvent` through `onEvent` to the ViewModel (e.g. `SetCoverFromPage`); display-only
  actions (Info) render inline; unfinished actions (Bookmark) ship **disabled** as a forward seam.

The two surfaces act on **different entities**, so they get **different action sets**:

- **Library grid** → a `CoverCard` represents a **`Series`** (`LibraryScreenContent.LibraryGrid`).
- **Series detail** → a `CoverCard` / `ConvertibleCoverCard` represents a **`ComicWithProgress`**
  (`SeriesDetailScreenContent`).

`CoverCard` currently wires tap via `.clickable(onClick = onClick)` — **no long-press.** It needs a
`combinedClickable` with an `onLongClick`. This plan and [[polish-10-cover-layout-revisit-plan]] both touch
`CoverCard`'s API; **sequence this after the layout revisit's API tidy** so long-press slots into the
consolidated surface rather than adding an eleventh loose param.

### What each action needs, and what already exists

| Action | Entity | Backing available today? |
|--------|--------|--------------------------|
| **Info** (title, series, issue, format, page count, path) | comic / series | Yes — all on the domain models; display-only. |
| **Mark as read / unread** | comic | `ReadProgressDao.upsert` / `deleteByHash` exist (keyed by `comicHash`); needs a repo method. **No schema change.** |
| **Mark series read / unread** | series | Same, iterated over the series' comics via `getComicsForSeries`. **No schema change.** |
| **Set as series cover** | comic | `LibraryRepository.setSeriesCover(seriesId, comicId)` exists. **No schema change.** |
| **Convert to CBZ / Edit metadata** | comic | Already implemented in `ConvertibleCoverCard`'s `MoreVert` menu — fold into the sheet. |
| **Share** | comic | FileProvider pipeline exists (`file_paths.xml`, manifest provider) but shares an *extracted page File*; the comic file is a SAF document URI (see Open questions). |
| **Remove from library** | comic / series | **No delete DAO today**, and a plain delete is re-added on the next scan. Needs a "hidden/excluded" flag → schema. **Deferred — see below.** |

### The "Remove from library" trap

A naive delete of the `ComicEntity`/`SeriesEntity` row is undone the next time `LibraryScanWorker`
runs, because the scan re-imports whatever is on disk (we do **not** delete the user's files — that's
the product promise). A durable "remove from library" therefore needs an **excluded/hidden flag** that
the scanner honours — which is a Room migration. [[library-power-plan]] already owns the next
migration (`v2 → v3`) and already lists a "Remove from library" action for its duplicate-detection
feature. **Decision: defer durable removal to [[library-power-plan]]**, and ship every no-schema action
now. This keeps this feature migration-free and independently shippable (like the layout revisit and
[[polish-12-multiple-library-roots-plan]]).

## Scope

**Included:**
- A pure action model mirroring `GestureDecisions.kt`: `CoverAction` (sealed) + `CoverActionItem` +
  pure `seriesCoverActions(...)` / `comicCoverActions(...)` builders, in `ui/library/`.
- A `CoverActionsSheet` composable mirroring `PageActionsSheet` (ModalBottomSheet of `SheetAction`
  rows). Extract the shared `SheetAction` row into `designsystem/` so reader and library share it.
- `CoverCard` gains an optional `onLongClick` (via `combinedClickable`), landing on the consolidated
  API from [[polish-10-cover-layout-revisit-plan]].
- **Library series card actions:** Info · Mark series read · Mark series unread. (Set-cover/share/remove
  are per-comic, not meaningful on a series aggregate — except a future "pick series cover" flow.)
- **Series-detail volume card actions:** Info · Mark read · Mark unread · Set as series cover · Convert
  to CBZ (when convertible) · Edit metadata. This **absorbs the existing `MoreVert` dropdown** in
  `ConvertibleCoverCard` into the long-press sheet (one discoverable gesture instead of a tiny
  corner-fighting icon — directly helps the [[polish-10-cover-layout-revisit-plan]] congestion).
- Repo methods + VM events for the mutating actions (mark read/unread, set series cover), following
  the reader's `SetCoverFromPage` → VM dispatch pattern (Context-free VM; no SAF in the VM).
- A disabled **"Remove from library"** row shipped as a forward seam (mirrors Bookmark), pointing at
  [[library-power-plan]].
- Unit tests for the pure action builders; VM tests for mark-read/unread and set-cover.

**Excluded:**
- Durable **Remove from library** (schema) → [[library-power-plan]].
- **Bookmark** (still an unbuilt reader concept) — not surfaced here.
- Multi-select / batch actions on covers (a separate library-power concern).
- The `HeroCarousel` — its cards are cinematic, not long-pressable here.

## Approach

Copy the reader's three-part shape exactly so the codebase has one action-sheet idiom:

1. **Pure model** (`ui/library/CoverActions.kt`): `sealed interface CoverAction { Info; MarkRead;
   MarkUnread; SetAsSeriesCover; Convert; EditMetadata; RemoveFromLibrary }`, `CoverActionItem(action,
   enabled)`, and two pure builders that take the entity + capability flags (e.g. `isConvertible`,
   `isCompleted`) and return the ordered, enabled/disabled list. Pure → unit-tested like
   `pageActions()`.
2. **Sheet** (`ui/library/CoverActionsSheet.kt`): `ModalBottomSheet` rendering the items via the
   shared `SheetAction` row (lifted from `PageActionsSheet` into `designsystem/SheetAction.kt` so both
   callers use it). Mutating rows call back through an `onAction: (CoverAction) -> Unit`; the screen
   translates that into a VM event. Info renders its detail inline (no navigation).
3. **Wiring:**
   - `CoverCard` — add `onLongClick: (() -> Unit)? = null`; switch the root to `combinedClickable`.
   - `LibraryScreenContent` — hold the pressed series in local sheet state; on long-press open
     `CoverActionsSheet` with `seriesCoverActions(series)`; dispatch to `LibraryViewModel`.
   - `SeriesDetailScreenContent` — same with `comicCoverActions(cwp, isConvertible)`; dispatch to
     `SeriesDetailViewModel`; **remove** the `MoreVert` dropdown from `ConvertibleCoverCard` (its
     Convert / Edit actions now live in the sheet). Grid-open and read stay as their existing on-cover
     buttons.
4. **Data/VM (no schema):**
   - `LibraryRepository.markComicRead(comicHash, pageCount)` → `readProgressDao.upsert(...)` with
     `completed = true`, page at last; `markComicUnread(comicHash)` → `deleteByHash`. A series-level
     `markSeriesRead/Unread(seriesId)` iterates `getComicsForSeries`.
   - Reuse `setSeriesCover(seriesId, comicId)` for "Set as series cover".
   - `LibraryViewModel` / `SeriesDetailViewModel` gain event handlers that call these in
     `viewModelScope` — mirroring `ReaderViewModel.setCoverFromPage`. No `Context`/SAF in the VM.

## Open questions

1. **What does "Share" send for a comic?** The reader shares an *extracted page File* via FileProvider;
   a comic's file is a **SAF document URI**, not a `File`. Options: (a) share the **cover thumbnail**
   (an app-internal `File` in `thumbs2/` — trivial, but shares a thumbnail not the book); (b)
   `ACTION_SEND` the **SAF document URI** directly with a read grant (shares the actual CBZ/PDF, but
   depends on the persisted permission and target-app handling). Recommend **(b)** for series-detail
   volumes, falling back to (a). Confirm — or drop Share from v1 and keep it reader-only.
2. **Series-card "Set cover".** A series has no single page to pick from a grid card. Offer "pick which
   volume's cover represents the series" (a volume picker → `setSeriesCover`)? Or leave series-cover
   selection to the per-volume "Set as series cover" action in series detail (simpler)? Recommend the
   latter for v1.
3. **Confirmation for Mark-series-unread** (wipes progress across every volume in the series) — inline
   confirm vs. a snackbar undo. Recommend snackbar-undo (non-destructive to files, reversible).

## Dependencies

None new. `combinedClickable` (foundation), `ModalBottomSheet` (Material 3), FileProvider, and
`ReadProgressDao` are all already in the project.

## Verification

- `assembleDebug` succeeds after each layer; `test` passes; `ktlintCheck` clean.
- **Unit:** `seriesCoverActions()` / `comicCoverActions()` return the right ordered, enabled/disabled
  lists for each capability combination (convertible vs not, read vs unread) — the `pageActions()`
  test as the model.
- **VM:** mark-read writes a completed `ReadProgress`; mark-unread deletes it; set-series-cover calls
  `setSeriesCover`; all off the main thread.
- **Manual:** long-press a series card → sheet with series actions; long-press a volume → sheet with
  volume actions incl. Convert (only when convertible) and Edit metadata; the old `MoreVert` corner
  icon is gone; "Remove from library" shows disabled with a "soon" affordance; marking read flips the
  `CoverCheckBadge` and marking unread clears it.
