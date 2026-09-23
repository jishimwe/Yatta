---
type: design
feature: polish-11-cover-long-press-actions
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-11-cover-long-press-actions
  - polish-backlog
---

# Cover Long-Press Actions — Design

## Overview

Library series cards and series-detail volume cards now open a long-press actions sheet, mirroring
the reader's `PageActionsSheet` idiom exactly: a pure action-list builder, a `ModalBottomSheet`
renderer, and `combinedClickable` on the card. Series-detail's old on-cover `⋮` overflow (Convert /
Edit metadata) is gone — those actions now live in the same sheet as everything else, closing the
TopEnd corner for good per polish-10's D3 decision.

## What was built

- `ui/designsystem/SheetAction.kt` — the reader's private `SheetAction` row composable, lifted out
  so `PageActionsSheet` and the new `CoverActionsSheet` share one row idiom. Gained an optional
  `supportingContent` slot (multi-line detail) alongside the existing `trailingContent`.
- `ui/library/CoverActions.kt` — pure model: `CoverAction` (`Info`, `MarkRead`, `MarkUnread`,
  `SetAsSeriesCover`, `Convert`, `EditMetadata`, `RemoveFromLibrary`), `CoverActionItem`, and two
  builders. `seriesCoverActions(series)` disables `MarkRead`/`MarkUnread` against the series'
  already-computed `ReadingStatus`. `comicCoverActions(cwp, isConvertible, hasEditMetadata)` disables
  `MarkRead` once completed / `MarkUnread` with no progress at all, and only includes `Convert` when
  `isConvertible` and `EditMetadata` when wired — no schema, no side effects, unit-tested like
  `pageActions()`.
- `ui/library/CoverActionsSheet.kt` — the `ModalBottomSheet`. Deliberately **domain-agnostic**
  (`title: String`, `items: List<CoverActionItem>`, `onAction`, `onDismiss`, `infoDetail: (@Composable
  () -> Unit)?`) rather than entity-specific like the reader's sheet — library has two distinct
  entities (`Series`, `ComicWithProgress`) sharing one sheet, so the caller builds the action list
  and the Info detail composable; the sheet just renders rows.
- `ui/designsystem/CoverCard.kt` — `onLongClick: (() -> Unit)? = null`, switched the root
  `.clickable` to `.combinedClickable(onClick, onLongClick)`.
- `ui/library/LibraryScreenContent.kt` — `actionsSheetSeries` state; `onLongClick` wired on both
  series `CoverCard` call sites in `LibraryGrid` (main grid and the "recently added" rail — both
  represent `Series`, so both get the same sheet). Private `SeriesInfoDetail` composes the Info
  row's detail (`"N vols · <status>"`).
- `ui/library/SeriesDetailScreenContent.kt` — **`ConvertibleCoverCard` deleted.** Its only content
  beyond a plain `CoverCard` was the `⋮` overflow Box/`DropdownMenu`; with Convert/Edit metadata
  moved into the long-press sheet, the two branches (`ConvertibleCoverCard` vs. plain `CoverCard`)
  collapsed into one `CoverCard` call site per volume, with `onLongClick` opening
  `CoverActionsSheet(comicCoverActions(cwp, isConvertible, hasEditMetadata = onEditMetadata != null))`.
  Private `ComicInfoDetail` renders format + page count on one line and the comic's file URI
  (ellipsized) on a second — the "path" field the plan's Info row called for.
- `data/LibraryRepository.kt` — gained `ReadProgressDao` as a constructor dependency, plus
  `markComicRead(comicHash, pageCount)` (upserts a completed row at the last page, preserving any
  existing reading mode/direction/fit mode, defaulting to Single/Ltr/Screen), `markComicUnread`
  (deletes the row), and `markSeriesRead`/`markSeriesUnread` (iterate `getComicsForSeries` and call
  the per-comic method for each — sequential, no schema change).
- `ui/library/LibraryViewModel.kt` / `SeriesDetailViewModel.kt` — thin `viewModelScope.launch` event
  handlers dispatching to the new repository methods, mirroring `ReaderViewModel.setCoverFromPage`.
  `SeriesDetailViewModel.setAsSeriesCover` reuses the existing `setSeriesCover(seriesId, comicId)`.
- `strings.xml` — `cover_actions_*` entries for the sheet's labels and the series Info detail's
  status words.
- Tests: `CoverActionsTest.kt` (10 cases covering ordering and every enabled/disabled combination),
  `SeriesDetailViewModelTest.kt` (new — mark-read/unread/set-cover delegate correctly), plus
  additions to `LibraryRepositoryTest.kt` (mark-read/unread at both comic and series scope) and
  `LibraryViewModelTest.kt` (series-level delegation).

## Design decisions

- **One shared sheet, not two.** `CoverActionsSheet` takes a pre-built `items` list and a caller-
  supplied `infoDetail` slot instead of switching on entity type internally — keeps the sheet a pure
  rendering shell and keeps `Series`/`ComicWithProgress`-specific logic (and their differing Info
  fields) in the two call sites, which already have the entity in scope.
- **`MarkRead`/`MarkUnread` are reused across scopes.** The same two `CoverAction` variants mean
  "mark this series" in the library sheet and "mark this volume" in the series-detail sheet — the
  sheet's title (series or volume name) disambiguates, same as the reader's `SetAsCover` needing no
  per-context variants.
- **`ConvertibleCoverCard` removed, not kept as a wrapper.** Once its `⋮` overflow moved into the
  long-press sheet, the composable had nothing left to add over a plain `CoverCard` — keeping it
  would have meant two near-duplicate branches for the same card. Collapsing to one call site was
  the direct consequence of "remove the `MoreVert` dropdown," not a drive-by refactor.
- **Share dropped from v1** (plan's open question 1) — not surfaced on either sheet; remains
  reader-only pending a real answer on SAF-document-URI sharing.
- **Series-card "set cover" not offered** (plan's open question 2) — per-volume "Set as series
  cover" in series-detail is the only path, per the plan's recommendation.
- **No confirmation on Mark-series-unread** (plan's open question 3, deferred). The plan recommended
  a snackbar-undo; this pass ships the bare action with no confirmation. See Known gaps.
- **Verified live on-device** (not just unit tests): long-pressed a library series card, confirmed
  the sheet's enabled/disabled rows, ran Mark-as-read across a 27-volume series, confirmed the
  status flipped to "Completed" and every volume's read-check appeared in series detail; long-
  pressed a volume card there, confirmed Info/Mark-read (disabled, already completed)/Mark-
  unread/Set-as-series-cover/Edit-metadata/Remove-from-library (disabled) with Convert correctly
  absent for an already-CBZ file, confirmed the old `⋮` icon is gone from every card, and confirmed
  Mark-as-unread cleared that volume's check.

## Known gaps

- ~~**Mark-series-unread has no undo/confirmation → #81.**~~ **Fixed 2026-09-23 (#81 closed).** The
  tray row's unread side now dispatches `SeriesSheetEvent.RequestMarkUnread`, revealing an inline
  confirm strip in place (plural body naming how many volumes' progress will be reset) with
  `Cancel` and a destructive confirm — same surface, no snackbar, no second scrim. Only the confirm
  tap reaches `SeriesSheetViewModel.markUnread`/`LibraryRepository.markSeriesUnread`; cancelling or
  dismissing never does (`SeriesSheetViewModelTest`). The strip itself, `InlineConfirmStrip`, was
  pulled out of `SettingsLibrarySection`'s remove-root row into `ui/designsystem/` so this is reuse,
  not a third copy — `SettingsStorageSection`'s clear-cover-thumbnails row now shares it too.
- **Durable "Remove from library"** ships disabled on both sheets, as planned — *no issue: deferred
  by design* to [[library-power-plan]]'s migration, re-baselined in [[phase5-remainder-plan]].
- **No androidx UI test exercises the sheet end-to-end** — *no issue: matches the screen.*
  `SeriesDetailScreenContent` gained instrumented coverage in the test-layer pass
  ([[test-layer-design]]); the sheet's own coverage remains the pure builder's unit tests, the
  VM/repository tests, and the manual on-device pass above.
