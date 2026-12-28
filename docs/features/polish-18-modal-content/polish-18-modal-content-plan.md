---
type: plan
feature: polish-18-modal-content
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-18-modal-content
---

# Modal Content Pass — Plan

> One of three plans from the post-implementation content review of [[unified-modals-design]].
> Siblings: [[anchored-modals-plan]] (shell geometry) and [[match-review-diff-plan]] (data reuse).
> This plan is the content-only pass: **no new architecture, no schema change, no new data source**
> beyond two aggregate DAO queries. It can ship first and does not block either sibling.
> Review artifact: https://claude.ai/code/artifact/3b154840-f1ce-450f-abbc-1f9dcd5b69e2

## Context

[[unified-modals-design]] shipped the modal **material** — one in-window `GlassModalHost`, real Haze
blur, one dismiss grammar, and the combined `ComicSheet`. It did not revisit what each surface puts
*inside* that glass. A pass over all six modals found the contents lagging the container in three
recurring ways:

1. **Dead affordances.** `PageActionsSheet` has two rows with `onClick = {}` — the exact pattern
   `CoverActions.kt`'s own doc comment records as purged from the cover sheet ("`Info` … was not an
   action at all"; `RemoveFromLibrary` "shipped a promise instead of a feature"). Both live on
   untouched in the reader.
2. **Missing content the surface already holds.** `ComicSheet` subscribes to `ComicWithProgress` and
   offers no way to read the comic. `ManageLibrariesSheet` asks "which root do you want to remove?"
   while showing nothing about any root. `MetadataMatchSheetContent` pre-fills a query and then waits
   for a tap.
3. **Token and pattern drift.** Three surfaces still colour themselves with `MaterialTheme.colorScheme`
   on glass — tokens tuned for the flat `#15171C` container that no longer sits behind them. The match
   sheet still renders the `CircularProgressIndicator` that [[design-language-plan]] §6 retired and that
   [[unified-modals-plan]] §1 opens by condemning **by name**.

## Scope

**Included:**

- Glass-token drift in the three remaining surfaces.
- `ComicSheet` view mode: a read action, a real progress readout, chip overflow, duplicated facts,
  a usable error state.
- `ComicSheet` edit mode: consolidate the per-row control cluster so nothing reflows while typing.
- `PageActionsSheet`: identity header, removal of the two inert rows, icon collision.
- `CoverActionsSheet` (series case): the actions D2 specified and never shipped.
- `ManageLibrariesSheet`: per-root facts, human-readable paths, per-root rescan, inline confirm.
- `MetadataMatchSheetContent`: skeleton, search-on-open, content sizing, a "no match" exit.
- New `strings.xml` entries for every label introduced.

**Excluded:**

- **Panel geometry and placement.** The `fillMaxWidth(0.6f)` pin, bottom-anchoring, entry motion, and
  the two-live-`PredictiveBackHandler` defect are [[anchored-modals-plan]]. This plan fixes the match
  sheet's *height* (content-driven, a correctness fix regardless of placement) and touches no widths.
- **The match review diff and the `ComicDetail` loader** — [[match-review-diff-plan]].
- **Bookmarks.** `PageAction.Bookmark` is removed here rather than implemented; durable bookmarks
  belong to [[reader-power-plan]].
- **Remove-from-library.** Still owned by [[library-power-plan]]'s durable removal.
- **Undo via snackbar.** There is no `Snackbar`/`SnackbarHost` anywhere in the app; introducing one is
  a new design-system component and a separate decision (see Open questions).

## Approach

Six independently shippable stages, ordered cheapest-and-safest first so each can land and be verified
on its own. Stage 1 is a pure find-and-replace with no behaviour change; stages 2–6 are one modal each,
so a regression is always attributable to one surface.

Two rules hold throughout:

- **Identity goes in the header, actions go in the list.** `YattaActionSheet` already has `leading`
  and `supporting` slots built for exactly this ([[polish-17-utility-surfaces-design]]). Every "row
  that only displays a value" in this plan is relocated into those slots rather than restyled.
- **No new control types.** Everything uses the existing `SheetAction`, `YattaField`,
  `YattaSlidingPillToggle`, `YattaButton`, `EmptyState`, `SheetCover` set from [[unified-controls-design]].

## Tasks

### Stage 1 — Glass-token drift *(no behaviour change)*

1. Replace `MaterialTheme.colorScheme.onSurfaceVariant` with `GlassMutedColor` in
   `SeriesInfoDetail` (`ui/library/LibraryScreenContent.kt:465`) and in `PageActionsSheet`'s
   `PageAction.Info` trailing text.
2. In `MetadataMatchSheetContent`, make the title's colour explicit (`GlassContentColor`) rather than
   inheriting `LocalContentColor`, and move the error/empty text off `colorScheme.error` /
   `onSurfaceVariant`. It currently renders correctly only because `GlassSheet` provides
   `LocalContentColor` — correct by accident, and the third time this trap has been logged
   ([[polish-17-utility-surfaces-design]], [[unified-modals-design]]).
3. Grep the app for `colorScheme.` inside any composable reachable from a sheet or dialog; fix or
   annotate each remaining hit.

### Stage 2 — `ComicSheet` view mode

4. **Add the read action.** A primary row above the existing action stack: *Continue · page N* when
   `cwp.progress` is non-null and incomplete, *Read* when there is no progress, *Read again* when
   `completed`. Dispatches a new `ComicSheetEvent.Read`, surfaced to the caller as a callback
   (navigation is the caller's concern — the sheet opens from both series detail and the reader, and
   the reader's own "read this" is a no-op it must not offer).
5. **Progress readout.** Replace the bare read/unread pill with a `page N of M` line plus a hairline
   bar, keeping `ComicSheetReadStatusToggle` as the trailing control. All values are already on `cwp`.
6. **De-duplicate the facts.** `format · pageCount` renders twice — once in the header, again verbatim
   in `ComicSheetFileFacts`. Drop it from the strip, leaving the folder label; promote volume/issue
   into the header eyebrow via `ComicDisplayName`.
7. **Fix chip overflow.** `ComicSheetChips` is a plain `Row`: a real genre string
   (`Action, Comedy, Drama, School Life, Sports`) pushes the publisher and direction chips off the
   surface with no wrap and no ellipsis. Move to `FlowRow` and split the comma-delimited genre into
   one chip per genre.
8. **Make the error state actionable.** `ComicSheetErrorBody` is one centred sentence. Add the failing
   file's name and a Retry that re-runs `loadDetails` — the common causes (transient SAF permission,
   a corrupt archive) are both worth a second attempt.
9. **Add Share and Show-in-files rows.** The reader can share a *page* via `FileProvider`; nothing can
   share the *book*. Reuse `PageActionsSheet`'s existing `FileProvider` pipeline, keeping the intent
   construction in the composable (Context concerns stay out of the ViewModel, per [[process]]).

### Stage 3 — `ComicSheet` edit mode

10. **Consolidate the per-row controls.** Each row currently carries the field plus a lock toggle plus
    a conditional reset (↺). The reset appears only when the value diverges from fetched, so it
    materialises *as the user types* and shifts the lock button under their thumb. Move lock state onto
    the field label as a tappable glyph, and offer reset as an inline *was: «fetched»* affordance under
    the field. One fixed trailing slot; nothing reflows during input.

### Stage 4 — `PageActionsSheet`

11. **Give the sheet an identity header.** `leading` = the page thumbnail (`PageThumbnailStore` already
    generates exactly this bitmap for the page grid); title = `ReaderUiState.Loaded.seriesVolumeLabel`
    (already resolved in `resolveNeighbours`); `supporting` = *page N of M*.
12. **Delete `PageAction.Info`.** Its only content is the count, which task 11 relocates. This removes
    an inert row rather than restyling one.
13. **Delete `PageAction.Bookmark`.** Permanently `onClick = {}` behind a real-looking label. It
    returns with [[reader-power-plan]], as a row that works.
14. **Resolve the icon collision and the silent disable.** Page info and Comic info both render
    `YattaIcons.Info` adjacently; give Comic info the book glyph. When `comicId` is null (no library
    record) **omit** the row rather than showing it disabled with no explanation.
15. **Add Save-to-gallery and Copy-image rows**, reusing the decode path Share already drives.

### Stage 5 — `CoverActionsSheet` (series case)

16. **Wire "Match metadata…".** D2 in [[unified-modals-plan]] specifies this row explicitly; it was
    never built, leaving `seriesCoverActions()` returning two items both consumed by the read/unread
    pill. The match flow already opens as a sheet from series detail (`onFindMetadata`) — hoist that
    trigger so the library grid can raise it too.
17. **Add "Read next".** `LibraryViewModel.onSeriesRead` already exists and already does
    `getComicsForSeries` → `selectReadTarget` → emit; the row is a second call site for a lambda the
    grid card is already passed. *(Labelling the row with the target volume costs an eager query —
    see Open questions.)*
18. **Add "Open series" and "Rescan this series".**
19. **Fix the header's supporting line.** It currently reads `12 volumes · In progress`, restating the
    status the pill directly below already shows. Change to `12 volumes · 4 read`.

### Stage 6 — `ManageLibrariesSheet` and `MetadataMatchSheetContent`

20. **Per-root facts.** Add `ComicDao`/`SeriesDao` count-by-library queries and show
    *N comics · M series · scanned <relative time>* as each root's supporting line. This is the only
    information that makes the sheet's destructive question answerable.
21. **Human-readable paths.** Replace the raw percent-encoded SAF tree URI with
    `ComicFilePath.folderLabel` (already used by `ComicSheetFileFacts`).
22. **Per-root rescan.** `ScanRepository.startScan(id, rootUri)` is already per-root; only the global
    entry point exists in the UI.
23. **Inline confirm.** Replace the `YattaDialog` — the app's only dialog, and the one that stacks a
    second scrim and a second `PredictiveBackHandler` over an open sheet — with a confirm strip that
    expands in the root's own row. State what is lost: *Removes 12 series (142 comics) from Yatta.
    Your files stay where they are.* That reassurance currently exists only in `ManageLibrariesSheet`'s
    KDoc. **This removes the last `YattaDialog` caller**; leave the component in place for future use.
24. **Use `EmptyState`** for the no-roots case instead of a bare `Text`.
25. **Replace the match sheet's spinner** with three result-card skeletons, matching `LibrarySkeleton`.
26. **Search on open.** `MetadataMatchViewModel` already normalises the series name into `query`; fire
    the search when it is non-blank instead of waiting for a tap.
27. **Content-size the match sheet.** Replace `fillMaxHeight(0.92f)` with the ceiling-not-target
    treatment `ComicSheetContent` already uses (`heightIn(max = maxHeight * 0.92f)` plus a
    `weight(1f, fill = false)` scrolling body).
28. **Add a "No match — leave as is" exit** in the empty state, recording the decision on the series so
    the flow has an outcome other than dismissal for scanlations, doujin, and indies with no MangaDex
    entry.
29. **Give the match sheet an identity header** — `YattaActionSheet` with `leading` = the series cover,
    `supporting` = *12 volumes · currently unmatched*.

## Open questions

- **Task 17's label.** "Read next" as an *action* is free. Labelling it *Continue: Vol. 4 · page 12*
  requires resolving the target eagerly when the sheet opens (one `getComicsForSeries` +
  `selectReadTarget`). Worth the query, or ship the unlabelled row?
- **Task 28's persistence (resolved, #92).** Deliberately unpersisted: matching is user-initiated,
  not automatic, so "No match — leave as is" is a plain exit. Revisit a `series.match_declined`
  column only if auto/batch matching or an unmatched filter is added later.
- **Undo instead of confirm (task 23).** Removing a root is fully reversible (one Room row; FK cascade;
  files untouched), which argues for optimistic removal plus undo over any confirmation. The app has no
  snackbar host at all, so this means a new design-system component. Inline confirm is planned as the
  cheaper fix — is the snackbar worth opening as its own item?
- **Task 13.** Removing Bookmark is the position [[polish-11-cover-long-press-actions-design]] took for
  `RemoveFromLibrary`. Confirm you'd rather lose the affordance than keep a visible placeholder.

## Verification

- `assembleDebug` succeeds after each stage; `test` and `ktlintCheck` pass.
- New unit tests: `comicSheetActions` includes the correct read row for each of the three progress
  states; genre-string → chip-list splitting; `seriesCoverActions` returns the new set;
  per-library count queries (DAO test).
- Existing `ComicSheetViewModelTest` and `MetadataMatchViewModel` tests stay green.
- **Manual, on the tablet** — several prior features in this codebase are still device-unverified, so
  none of the below is optional:
  - A comic with a five-genre `ComicInfo.xml` shows every chip wrapped, none clipped (task 7).
  - A comic with progress opens with *Continue · page N*; a fresh one with *Read*; a completed one
    with *Read again* (task 4).
  - Typing in an edit field does not move the lock control (task 10).
  - Long-press a page: header shows the thumbnail and the volume label; no inert rows remain (11–14).
  - Long-press a library series: Match metadata, Read next, Open, Rescan all work (16–18).
  - Manage libraries shows counts and a readable path; removing a root confirms inline, with no second
    scrim, and Back resolves unambiguously (20–23).
  - Find metadata opens already searching, with results, at a height that fits them (25–27).
