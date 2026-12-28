---
type: design
feature: polish-18-modal-content
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-18-modal-content
  - polish-backlog
---

# Modal Content Pass — Design

## Overview

All six stages of the plan shipped in one pass: glass-token drift fixed across the remaining
surfaces, `ComicSheet` gained a working read action, a real progress readout, wrapped chips, and an
actionable error state (view mode) plus a non-reflowing lock/reset layout (edit mode),
`PageActionsSheet` gained an identity header and two new rows after losing its two inert ones,
`CoverActionsSheet`'s series case gained the four rows D2 always specified, and
`ManageLibrariesSheet`/`MetadataMatchSheetContent` both gained the facts and sizing they were
missing. `assembleDebug`, the full unit-test suite, and `ktlintCheck` all pass; `compileDebugAndroidTestKotlin`
compiles the new DAO test. **Device-verified 2026-07-19** on a Galaxy Tab S11 Ultra against the
plan's own manual checklist — see Known gaps for the one real bug the pass caught and fixed.

## What was built

### Stage 1 — glass-token drift

Most of the drift the plan named (`SeriesInfoDetail`, `PageActionsSheet`'s `Info` row) had already
been fixed by earlier work; the pass found and fixed the remaining live cases:

- `ui/designsystem/FloatingGlass.kt`: new `GlassErrorColor` — a fixed constant (the dark scheme's own
  `error` value) for the same reason `GlassContentColor`/`GlassMutedColor` are fixed: `GlassTint`
  always darkens toward black regardless of the app's light/dark theme, so a light-theme
  `colorScheme.error` (tuned for a bright `surface`) would under-contrast on glass.
- `ui/metadata/MetadataMatchSheetContent.kt`: title, error, and empty-title text made explicit
  (`GlassContentColor`/`GlassErrorColor`) instead of relying on inherited `LocalContentColor`.
- `ui/metadata/MetadataSearchResultCard.kt`: title/subtitle/icon moved off `colorScheme.onSurfaceVariant`
  onto `GlassContentColor`/`GlassMutedColor` — this card is reachable from the search sheet's
  `LazyColumn`, so it carries the same drift the sheet itself did.
- `ui/comic/ComicSheetEditBody.kt`: the save-error `Text` moved off `colorScheme.error` onto
  `GlassErrorColor`.

`ui/metadata/MatchModeBar.kt` and `ui/metadata/MatchDiffSheet.kt` were left alone: the bar is grid
chrome, not modal content, and the diff sheet belongs to the sibling
[[match-review-diff-plan]].

### Stage 2 — `ComicSheet` view mode

- **Read action** (task 4): `ComicSheetState.kt` gains `ComicSheetReadState` (`Read`/`Continue(page)`/
  `ReadAgain`) and the pure `comicSheetReadState(cwp)` that picks between them — kept separate from
  `comicSheetActions()`'s own `@Composable` label resolution so the decision itself is unit-testable
  without a Compose rule. `ComicSheetEvent.Read` is intercepted by `ComicSheetContent`'s own
  `dispatch` wrapper before it reaches `ComicSheetViewModel` (which only has a documented no-op
  branch for it) — opening the reader is the caller's navigation, not the sheet's. `ComicSheet`/
  `ComicSheetContent` gain `onRead: (() -> Unit)? = null`; `SeriesDetailGrid` wires it to
  `onComicTap(cwp)`, the reader's own "Comic info…" entry point leaves it null so the row is omitted
  entirely (`comicSheetActions(state, canRead = onRead != null)`).
- **Progress readout** (task 5): new `ComicSheetProgressRow` replaces the bare
  `ComicSheetReadStatusToggle` call — "Page N of M" (or "Not started") plus a hairline
  `LinearProgressIndicator`, with the read/unread toggle kept as the trailing control.
- **De-duplicated facts** (task 6): `ComicSheetFileFacts` now takes only `fileUri` and shows the
  folder label; the header's third line (`format · pageCount`) is untouched and is now the only
  place that fact lives. The header's eyebrow, previously bare `seriesName`, now appends
  `"· Vol. NN"` from `comic.issueNumber` when present — the only place volume/issue was visible at
  all when the title is a genuine custom one (not a `"Series — Vol. NN"` restatement
  `ComicDisplayName.label` already folds it into).
- **Chip overflow** (task 7): `ComicSheetChips` moved from `Row` to `FlowRow`; the pure `splitGenres`
  (`ComicSheetViewSections.kt`) turns a comma-delimited genre string into one chip per genre instead
  of one unwrappable chip.
- **Actionable error state** (task 8): `ComicSheetEvent.Retry` re-runs a one-shot
  `comicDetailLoader.observe(comicId).first()` and either reloads or stays on `Error`.
  `ComicSheetUiState.Error` stays a plain `data object` — deliberately, see Known gaps below — but
  the body now names the situation ("no longer in your library") and offers a `YattaTonalButton`
  Retry instead of one dead-end sentence.
- **Share / Show-in-files** (task 9): two new rows built inline in `ComicSheetViewBody` (not part of
  the pure `comicSheetActions()` list — they need `Context`, not a `ComicSheetEvent`), omitted for
  `FORMAT_FOLDER`. Share is `ACTION_SEND` on the comic's own SAF `content://` URI directly — no
  `FileProvider` needed, unlike the reader's page share, because `comic.fileUri` is already a
  `content://` document. Show-in-files is `ACTION_VIEW` on the same URI, wrapped in `runCatching`
  since it depends on whatever the OS resolves for the SAF authority.

### Stage 3 — `ComicSheet` edit mode

- `YattaField` gains an optional `labelTrailing: (@Composable () -> Unit)? = null` slot, rendered in
  a `Row` beside the label text — parameterizing the existing single field component rather than a
  new one.
- `ComicSheetFieldSections.kt`'s `ComicMetadataTextField`: the lock toggle moved into that slot (a
  28dp glyph, always present), and the reset-to-fetched affordance moved from a trailing `IconButton`
  that only *appeared* once the value diverged (shifting the lock button sideways under a fast
  typist's thumb) to a `"↺ Was: «fetched»"` row **under** the field — its appearance only grows the
  field downward, never moves a control that's mid-tap.

### Stage 4 — `PageActionsSheet`

- Identity header: `leading` is a 40dp thumbnail via the same `thumbnailFile` lambda the page grid
  already uses (`PageThumbnailStore`, no extra decode); `title` is `seriesVolumeLabel` (falling back
  to `"Page N"`); `supporting` is `"Page N of M"`.
- `PageAction.Info` and `PageAction.Bookmark` are deleted (tasks 12–13) — `Info`'s only content moved
  into the header above; `Bookmark` was permanently `onClick = {}`.
- `PageAction.ComicInfo` now uses `YattaIcons.BookOpen` (a newly vendored regular-weight glyph,
  distinct from `Info`'s icon) and is omitted entirely — not shown disabled — when `comicId` is null
  (task 14).
- `PageAction.SaveToGallery` / `CopyImage` (task 15) reuse the same `getPageFile` full-resolution
  extraction Share already drives: save writes straight into `MediaStore` (no permission needed on
  min SDK 34 for the app's own media), copy reuses the exact `FileProvider` URI Share builds and
  puts it on the clipboard.
- Four new vendored Phosphor icons (`ph_book_open`, `ph_download_simple`, `ph_copy`,
  `ph_caret_right`), pulled from the same pinned `phosphor-icons/core` commit the existing 23 came
  from, registered on `YattaIcons`.

### Stage 5 — `CoverActionsSheet` (series case)

- `CoverAction` gains `MatchMetadata`/`ReadNext`/`OpenSeries`/`RescanSeries`; `seriesCoverActions`
  always includes all four (none depend on read state).
- **Match metadata** (task 16): the library grid had no ViewModel-owned match flow to call into, so
  the trigger is hoisted through navigation instead — `Routes.SERIES` gained an `?openMatch={bool}`
  query arg, `LibraryScreen`/`SeriesDetailScreen` thread a `startWithMatch` flag that seeds
  `findMetadata`'s initial state. `Read next`/`Open series` reuse the callbacks the grid already
  had (`onSeriesRead`, `onSeriesTap`); `Rescan this series` is `LibraryViewModel.rescanSeries` —
  looks up the series' own library and calls `ScanRepository.startScan`, the same "rescan the whole
  root a series lives under" pattern `ComicSheetViewModel.enqueueRescan` already uses after a save.
- **Header fix** (task 19): `Series` gains `completedCount: Int = 0`, populated for free from
  `SeriesWithStats`'s already-computed aggregate (no new query) — the header now reads
  `"12 volumes · 4 read"` instead of restating the status pill's own word directly below it.

### Stage 6 — `ManageLibrariesSheet` + `MetadataMatchSheetContent`

- **Per-root facts** (task 20): new `ComicDao.getComicCountForLibrary`/`SeriesDao.getSeriesCountForLibrary`
  queries (a join through `series.library_id`, since comics have none of their own), wrapped as
  `LibraryRepository.getLibraryStats` → `LibraryUiState.Loaded.libraryStats: Map<Long, LibraryStats>`.
  The row shows `"N comics · M series · added <relative time>"` — **"added", not "scanned"**: the
  plan's own wording, but there is no persisted last-scan timestamp anywhere in the schema, and
  adding one would be exactly the schema change the plan's own scope excludes ("no schema change...
  beyond two aggregate DAO queries"). `Library.addedAt` is the one timestamp already on hand.
- **Human-readable paths** (task 21): `ComicFilePath` gains `rootLabel(rootUri)` — `folderLabel`'s
  `dropLast(1)` assumes the URI's last segment is a filename to exclude, which is wrong for a root's
  own tree URI (it would drop the root's actual last folder).
- **Per-root rescan / inline confirm / EmptyState** (tasks 22–24): each row gets its own rescan
  `IconButton` (`LibraryViewModel.rescanLibrary`); the remove confirmation is an `AnimatedVisibility`
  strip under the row (`"Removes N series (M comics)…"`) instead of a second `YattaDialog` —
  **this removes the last `YattaDialog` caller**, the component stays for future use; the no-roots
  case uses `EmptyState`.
- **Skeleton / search-on-open / sizing / no-match exit / header** (tasks 25–29):
  `MetadataSearchResultSkeleton` (three, card-shaped) replaces the `CircularProgressIndicator`;
  search-on-open was **already implemented** (`MetadataMatchViewModel.init` already calls
  `runSearch(query)` when the normalized query is non-blank) — no change needed there. `YattaActionSheet`
  gains an optional `maxHeightFraction: Float?` (default null, zero behavior change for every other
  caller) that caps the whole sheet — header included — at that fraction via `BoxWithConstraints`,
  the same ceiling-not-target recipe `ComicSheetContent` already used; the match sheet is the one
  caller that opts in (`0.92f`), replacing `fillMaxHeight(0.92f)`. The empty-results state gains a
  `"No match — leave as is"` button that just dismisses (see Design decisions on persistence). The sheet
  now uses `YattaActionSheet`'s header: `leading` is the **local** series' cover (`localSeries`,
  threaded from `SeriesDetailScreen`'s own `SeriesDetailViewModel` state — not
  `MetadataMatchUiState.Review.series`, the remote MangaDex result, which doesn't exist yet at the
  search step), `supporting` is `"N volumes · Matched to MangaDex"` / `"…· Never matched"` (reusing
  `SeriesInfoDetail`'s own strings).

### Follow-up: animation and icon-button fixes from device testing

Device verification surfaced two `AnchoredGlassSheet` animation quirks (the anchored floating panel
`GlassSheet` dispatches to on wide/tablet windows) plus a button-consistency question, all fixed the
same session:

- **"Opens at the wrong size, then resizes."** `AnchoredGlassSheet` positions itself via
  `AnchoredPlacement.solve(anchor, contentSize, …)`, but `contentSize`'s height starts as a *guessed*
  placeholder (`220.dp` capped) before the real content is measured — the panel animated in against
  that guess, then `onSizeChanged` corrected the height moments later, triggering a second, visible
  re-settle. Fixed with a `hasMeasuredOnce` gate: the panel stays invisible (`alpha = 0`) and
  un-animated until the first real `onSizeChanged` measurement lands, then plays exactly one settle
  — from the anchor to the now-correct resting rect. A later *genuine* resize (rotation, an async
  cover image growing the content) still re-settles visibly, same as before.
- **"Lingers too long at the end."** `Motion.spatialRect` (the spring driving every settle — entry,
  drag spring-back, commit) had no `visibilityThreshold`, so it fell back to
  `Spring.DefaultDisplacementThreshold` (0.01) applied to *every* `Rect` component regardless of the
  type's actual units. For a screen-space `Rect` in raw pixels, 0.01px is an imperceptible target
  that still costs a long invisible tail to reach — and since `AnchoredGlassSheet.commitDismiss()`
  awaits the settle animation's actual completion before calling `onDismiss()`, that tail visibly
  delayed the sheet's disappearance on dismiss. Fixed by giving `spatialRect` an explicit
  `Rect(0.5f, 0.5f, 0.5f, 0.5f)` threshold — below any real display's precision, so it can only trim
  dead tail, never visible motion. This also affects `CoverSharedElement`'s cover-flight transition,
  which shares the same spec (a likely-latent version of the same issue, not separately reported).
- **Icon buttons made "more inline with the rest of the app."** Every sheet's header/utility icon
  button (`ComicSheet`'s edit pencil and close ×, `ManageLibrariesSheet`'s per-root rescan and
  delete) was a bare Material `IconButton` — no fill, border, or shape at rest, the one place a stock
  Material control survived after `YattaField`/`YattaButton` already fixed this class of issue
  everywhere else. New `ui/designsystem/SheetIconButton.kt`: a quiet 40dp circle, a barely-there
  white fill (5%) plus the same `GlassBorderColor` border every other glass edge in the app already
  draws — deliberately **not** another `FloatingGlassCircle` (that primitive draws its own live
  blur; stacking a second glass material on a sheet's own would be glass-on-glass). Replaces all 6
  bare `IconButton` call sites across `ComicSheetContent.kt` and `ManageLibrariesSheet.kt`; confirmed
  on-device.

## Design decisions

- **Task 17's label shipped unlabelled.** The plan's own open question: labelling "Read next" with
  its target volume costs an eager `getComicsForSeries` + `selectReadTarget` query at sheet-open
  time. Given the row is otherwise free (the callback already exists), the plain label was chosen —
  cheaper, and consistent with `CoverActionsSheet`'s comic case, which doesn't label its own actions
  with previews either.
- **Task 28 has no persistence, by design (#92).** "No match — leave as is" exits the flow and
  writes nothing. Because metadata matching is purely user-initiated (no auto-match pass or
  unmatched filter), persisting a `series.match_declined` flag would add a schema column with no
  active consumer. Revisit if automatic/batch matching is ever introduced.
- **Task 23 is inline confirm, not undo.** The plan flagged undo-via-snackbar as arguably the more
  correct fix (removal is fully reversible — one Room row, FK cascade, files untouched) but noted the
  app has no `SnackbarHost` at all. Inline confirm was the plan's own "cheaper fix," kept as-is; a
  snackbar is still open as its own item if wanted later.
- **`ComicSheetEvent.Read` is intercepted in the composable, not routed through the ViewModel.**
  The plan describes the row as "dispatching a new `ComicSheetEvent.Read`" — implemented literally
  (the event exists, `comicSheetActions()` still emits it so the row stays purely data-driven and
  testable), but the actual navigation is caught by `ComicSheetContent`'s `dispatch` wrapper before
  `viewModel::onEvent` ever sees it, keeping the ViewModel free of a caller-supplied navigation
  callback it would otherwise have to carry just to immediately hand back.
- **`YattaActionSheet` and `YattaField` were both parameterized, not replaced.** `maxHeightFraction`
  and `labelTrailing` are optional, default-null additions to the two existing shared primitives —
  consistent with the plan's "no new control types" rule — rather than new sheet/field variants.
- **Icons were vendored from the pinned upstream commit, not invented.** The four new Phosphor icons
  were pulled from `phosphor-icons/core`'s exact pinned commit (the same one `YattaIcons.kt`'s own
  doc records), not approximated — the path data is load-bearing (a wrong path silently renders a
  blank or broken glyph) and this codebase's own convention already documents exactly where to get
  it right.

## Known gaps

- **Device-verified 2026-07-19**, breaking this feature's streak of prior polish passes that shipped
  unverified. Confirmed on a Galaxy Tab S11 Ultra against real library data (12 series, 329 comics):
  `CoverActionsSheet`'s four new series rows (Match metadata/Read next/Open series/Rescan) and its
  "N read" header fix; `ComicSheet` view mode's Continue/Read-again row, wrapped multi-genre chips
  (a real 6-chip `ComicInfo.xml`), the header eyebrow/volume line, and de-duplicated facts; edit
  mode's lock glyph staying fixed under live typing; `PageActionsSheet`'s identity header
  (thumbnail decodes correctly), the absence of Info/Bookmark, and the reader's own `ComicSheet`
  entry correctly omitting the Read row; `ManageLibrariesSheet`'s per-root counts/path, per-root
  rescan (triggered a real scan), and the inline confirm strip (no second scrim, Cancel works);
  `MetadataMatchSheetContent`'s pre-searched open, live MangaDex results, and content-sized height.
  The instrumented tests (the new `DaoTest` addition) were not run *at the time*; they have run on
  the Gradle Managed Device since 2026-08-02 ([[test-layer-design]]), so that half is closed too.
- **One real bug found and fixed during this pass**: `ComicSheetProgressRow` originally placed
  `YattaSlidingPillToggle` as a `Row` sibling next to the weighted "Page N of M" text column.
  `YattaSlidingPillToggle` always applies `Modifier.fillMaxWidth()` internally (every other caller
  uses it as a full-width standalone control), so the toggle claimed the entire row's width and
  starved the text column down to near-zero — the page text wrapped one character per line,
  overlapping the toggle. Fixed by stacking the toggle below the readout (full width, its own line)
  instead of beside it; confirmed fixed on-device. This is worth remembering as a general hazard:
  `YattaSlidingPillToggle` cannot be used as a `Row` sibling with anything that needs the remaining
  width.
- **`ComicSheetUiState.Error` still carries no data** — *no issue: an architectural limit, not a
  defect.* The state fires when the comic's Room row is gone entirely, so there is no filename to
  show; the plan's "add the failing file's name" isn't literally possible without caching
  identifying info before the row disappears, which would be a larger structural change than this
  pass's scope. The message names the situation instead ("no longer in your library"), and Retry
  gives it a real action.
- **"Show in files" is best-effort and unconfirmed on a device → #90.** `ACTION_VIEW` on the comic's
  own SAF document: Android has no universal "reveal in file manager" intent for an arbitrary
  `content://` document, so whether it lands depends on the installed file manager. Never tried on
  hardware.
