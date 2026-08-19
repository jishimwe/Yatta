---
type: design
feature: modal-grammar
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/modal-grammar
---

# Modal Grammar — Design

## Overview

All six stages of the plan shipped, each as its own commit. The app's six modal surfaces now agree
on exactly two header languages instead of two ad hoc ones; every sheet has a visible close on the
anchored/tablet panel; series/comic facts render through one pure formatter each instead of three
disagreeing string resources; the comic sheet can reach a comic's own series and its match flow
(closing the reader's dead end); `ManageLibrariesSheet`'s "Add folder" reads as the panel's one
real job instead of its faintest row; `MatchDiffSheet` no longer spins and its lock glyph is no
longer silently inert; and the series — the last domain-agnostic shell fed by a caller — is now a
real sheet with its own ViewModel, showing author/artist/demographic/genre/year data the app had
never surfaced anywhere before. `assembleDebug`, the full unit-test suite, and `ktlintCheck` all
pass after every stage. **Not device-verified** — no emulator was available in the implementing
session; see Known gaps.

## What was built

### Stage 1 — the close affordance

`YattaBottomSheet.kt`'s private `SheetHeader` (backing `YattaActionSheet`) gained a trailing close
(✕) via `SheetIconButton`, routed through `modalDismiss(onDismiss)` so it plays the sheet's exit
animation rather than cutting straight to removal. `YattaActionSheetBody`/`YattaActionSheet`
thread `onDismiss` down to it; the `@Preview` gained a no-op `onDismiss = {}` at both call sites.
This is the one change every task-panel-family sheet inherited automatically in Stage 3 once
`SheetHeader` was renamed/extracted to `TaskPanelHeader`.

### Stage 2 — one source of truth for facts

`model/SeriesFacts.kt` / `model/ComicFacts.kt`: pure data classes (`SeriesFacts` — volume count,
completed count, matched, status, direction; `ComicFacts` — format, page count, formatted volume
number, progress fraction) plus a plain extraction function each, fully unit-tested
(`SeriesFactsTest`, `ComicFactsTest`). Deliberately **data, not pre-rendered strings** — the actual
phrases need `stringResource`/`pluralStringResource` for locale-correct pluralization, which a
Compose-free function can't call. A render-side companion, `ui/designsystem/ObjectFacts.kt`
(`seriesFactsStrings`/`comicFactsStrings`), resolves the pure data into the exact wording every
adopting surface now shares.

Adopted in `SeriesInfoDetail` (retired in Stage 5), `MetadataMatchSheetContent`'s header,
`ComicSheetHeader`, and the series-detail hero (`SeriesHeaderText` in `SeriesDetailHeader.kt`) —
the hero's own "N issues · Ongoing" phrasing now says "N vols" like the other two surfaces do,
closing finding 3. `cover_actions_completed_count` is deleted; `series_info_read_count` survives as
the one canonical "N of M read" phrase.

**Deviation, flagged for review:** `PageActionsSheet`'s and `MatchDiffSheet`'s headers were *not*
forced onto `ComicFacts`/`SeriesFacts` in this stage. Neither had a live duplicate-resource bug to
fix — `PageActionsSheet`'s page-count text has no full `ComicWithProgress` to build a real
`ComicFacts` from (only loose reader-state fields), and `MatchDiffSheet`'s per-comic "Vol. X"/"No
match" line already used the single canonical `metadata_match_entry_volume`/`_unmatched` pair
(shared with `MatchModeCoverCard`) before this plan touched anything. Both migrated onto the
shared `ObjectSheetHeader` structurally in Stage 3, which is where the plan's own task 6 inclusion
of these two headers is satisfied in substance.

### Stage 3 — the two headers

`designsystem/ObjectSheetHeader.kt` (new) — seed wash, `ObjectSheetArtWidth = 72.dp` (one size
across the family, resolving the plan's own open question in favor of the recommendation),
eyebrow/name/facts, an optional `CoverProgress` line, a trailing glyph row (hand-offs → edit →
close). `designsystem/TaskPanelHeader.kt` (new) — title, optional 40 dp subject strip
(`leading`/`supporting`), close; extracted verbatim from `YattaActionSheet`'s private `SheetHeader`.

Migration:
- `ComicSheetHeader` (`ui/comic/ComicSheetContent.kt`) now delegates to `ObjectSheetHeader` instead
  of hand-rolling its own Row/Column — the title FLIP (`ComicSheetTitleFlip`) is passed as the
  `name` slot, exactly as task 10 specifies.
- `CoverActionsSheet` and `PageActionsSheet` — both object-sheet-family members — moved off
  `YattaActionSheet` (now firmly the task-panel shell) onto `YattaBottomSheet` + `ObjectSheetHeader`
  directly. Real, visible consequences: `CoverActionsSheet`'s series title and
  `PageActionsSheet`'s page title move from `titleMedium` to `headlineSmall`; `PageActionsSheet`'s
  thumbnail grows from 40 dp to 72 dp.
- `ManageLibrariesSheet`, `MetadataMatchSheetContent`, `MatchDiffSheet` needed **zero call-site
  changes** — they still call `YattaActionSheet`, which now calls the shared `TaskPanelHeader`
  internally instead of its old private, duplicate one.

`ComicSheetProgressRow`'s `LinearProgressIndicator` is replaced by `CoverProgress` (task 11, rule
3) — it now hides entirely at `0f` instead of drawing an empty track, which is `CoverProgress`'s
own pre-existing, intentional behavior everywhere else it's used.

### Stage 4 — verbs, emphasis, and the spinner

`ComicSheetActionRow.kt` gained `ComicSheetEvent.MatchMetadata`/`OpenSeries`, plus a pure
`comicSheetTrayEvents(state, hasMatchMetadata, hasOpenSeries)` split out from the `@Composable`
label mapper — the codebase's established pure-logic/Composable-render split
(`comicSheetReadState`/`comicSheetReadLabel`), needed here because a `@Composable` function can't
be called from a plain JUnit test. Both new verbs are caller-supplied navigation, like `onRead`:
`ComicSheetContent`/`ComicSheet` gain `onMatchMetadata`/`onOpenSeries: ((seriesId: Long) -> Unit)?`,
intercepted in `ComicSheetViewBody`'s `dispatch` before reaching `ComicSheetViewModel` (which only
carries documented no-op branches for them). Wired end-to-end from the reader:
`ReaderScreenContent`/`ReaderScreen` gain the same two parameters, threaded to the "Comic info…"
`ComicSheet` call; `YattaNavHost` supplies the real navigation — close the reader overlay, then
`navController.navigate(Routes.series(seriesId))` / `Routes.series(seriesId, openMatch = true)`.

**Deviation, flagged for review:** the two new verbs are wired **only at the reader's entry
point**, not at `SeriesDetailGrid`'s comic long-press. `onMatchMetadata`/`onOpenSeries` default to
null there, so the tray simply omits both rows for that entry point. Reasoning: "Open series" from
series-detail's own comic long-press would be a near no-op (you're already on that series' page —
the same judgement call the action-parity table makes for `SeriesSheet` itself, which also drops
`OpenSeries`), and "Match metadata" is already one tap away via series-detail's own header button.
The parity table's "Comic: add" doesn't explicitly carve out per-entry-point exceptions the way
`onRead`'s doc does, so this is a judgement call worth a second look, not a table-mandated
exclusion.

`ManageLibrariesSheet`'s "Add folder" row moved from a plain `SheetAction` (the panel's faintest
row) to a centered `YattaTonalButton` — a task panel's own control, not an imported seeded primary.

`MatchDiffSheet`'s `CircularProgressIndicator` is replaced by a field-shaped skeleton
(`DiffFieldRowSkeleton`, four repeats) matching `MetadataSearchResultSkeleton`'s bar recipe. The
lock glyph on a `Locked` field gains a visible caption using `metadata_match_diff_locked_note` — a
string resource that already existed in `strings.xml` but had never been wired to anything —
mirroring the existing `NotApplicable` status's own caption pattern exactly, so the row now reads
as unmistakably read-only instead of an inert control.

### Stage 5 — `SeriesSheet`

New `ui/series/` package: `SeriesSheet.kt` (entry + VM host, mirroring `ComicSheet.kt`),
`SeriesSheetViewModel.kt` (assisted-injected on `seriesId`, self-sufficient — mark read/unread and
rescan call `LibraryRepository`/`ScanRepository` directly rather than borrowing from
`LibraryViewModel`, exactly as `ComicSheetViewModel` doesn't borrow from `SeriesDetailViewModel`),
`SeriesSheetState.kt` (`SeriesSheetUiState`/`SeriesSheetEvent`), `SeriesSheetActionRow.kt` (pure
`seriesSheetTrayEvents` + `@Composable` label mapper, same split as the comic sheet's), and
`SeriesSheetContent.kt`/`SeriesSheetSections.kt` (header + body + loading/error states).

View mode decodes `series.fetched_json` into `SeriesMetadata` — the exact decode pattern
`ComicDetailLoader` already established (`runCatching { … }.getOrNull()?.let { Json.decodeFromString(...) }`)
— redone on every emission rather than split into a separate one-shot tier, since
`LibraryRepository.getFetchedJson` is itself a cheap Room column read, not real file IO the way
`ComicDetailLoader`'s archive-open tier is. This surfaces author, artist, demographic, genres, and
year — fields `Series` itself has never carried and no prior surface ever showed.

The header adopts `ObjectSheetHeader` with a `CoverProgress` line (`completedCount / comicCount`).
The tray ports the retired `CoverActionsSheet`'s series verbs (mark read/unread as a single
toggling event — mirroring the old sheet's own visual collapse of the two, which never let an
in-progress series revert to unread through this control either; match metadata; rescan) **minus
Open series**, which the action-parity table drops for this surface (the sheet already shows
everything series-detail's own identity would, so a jump to that page from here would be a near
no-op — unlike `ComicSheet`'s `OpenSeries`, which crosses from the reader to a screen with
genuinely different content).

`CoverActionsSheet.kt`, `CoverActions.kt` (`comicCoverActions`/`CoverAction`/`CoverActionItem`/
`seriesCoverActions`, all fully dead once the series case retires — `comicCoverActions` had no
caller since polish-18/unified-modals moved the comic case to `ComicSheet`), and
`SeriesInfoDetail` are deleted. `LibraryScreenContent`/`LibraryScreen` wire the library grid's
series long-press to `SeriesSheet`; the now-unused `onMarkSeriesRead`/`onMarkSeriesUnread`/
`onRescanSeries` plumbing is removed from both. `LibraryViewModel.markSeriesRead`/`markSeriesUnread`/
`rescanSeries` are kept as-is — still a valid, tested public API, just no longer wired to this one
UI surface; deleting them would have meant touching `LibraryViewModelTest.kt`, not authorized by
this plan.

### Stage 6 — the rule, written down

`design-language-plan.md` §6 gains a "Modal grammar — two families, never mixed" subsection
alongside the six-rule motion grammar in §7, naming `ObjectSheetHeader`/`TaskPanelHeader` and each
family's contract; §9's code-mapping table gains a row pointing at this design doc. This document.

## Design decisions

- **`ObjectSheetHeader`'s `facts` slot is a composable, not a string.** The plan's prose describes
  "eyebrow / name / facts" as three simple slots, but every real adopter needs more than one line
  under the name (a fact line, sometimes chips, sometimes a credit row) — the slot is
  `(@Composable ColumnScope.() -> Unit)?`, a strict superset of a plain string, matching
  `TaskPanelHeader`'s pre-existing `supporting` slot shape.
- **`comicSheetTrayEvents`/`seriesSheetTrayEvents` are new pure functions, not a repurposing of the
  old `CoverAction` enum.** `ComicSheetActionRow.kt` was already `@Composable`-only before this
  plan; splitting a pure event-list builder out of it (rather than leaving the whole thing
  Composable) is what makes "comicSheetActions includes the two new verbs" and "seriesSheetActions
  parity with the table" unit-testable at all — a `@Composable` function cannot be called from a
  plain JUnit test in this codebase (no Robolectric/compose-test-junit4 in the `test` source set).
- **`SeriesSheetViewModel.retry()` re-reads once rather than restarting `init`'s collector.** Mirrors
  `ComicSheetViewModel.retry()`'s own documented reasoning exactly — re-launching the live
  `collect` a second time on every retry tap would stack parallel collectors.
- **The object-sheet art size question is resolved at 72 dp**, the plan's own recommendation —
  `PageActionsSheet`'s thumbnail and `CoverActionsSheet`'s (now `SeriesSheet`'s) cover both grew to
  match `ComicSheet`'s existing size, rather than shrinking `ComicSheet`'s down to 40 dp.

## Known gaps

- **Device verification → #90.** No emulator was available in the implementing session, so none of
  the plan's manual checklist ran here. Part of it has been seen since: the 2026-08-10 device pass
  confirmed `ComicSheet` opening anchored from its origin cover with full polish-18 content, and
  #27 confirmed sheet rows focus as single TalkBack nodes with correct checked state. What is still
  unseen — the anchored/tablet close affordance on *every* sheet, one series stating the same facts
  across sheet/hero/match-panel, one header language across a series-then-volume long-press, and the
  reader's *Comic info → Open series* leaving the reader — is enumerated in #90.
- **Comic-level Match metadata / Open series are reader-only** — *no issue: a deliberate scope call*
  (see Stage 4's deviation note above), not a table-mandated exclusion. Worth a second look if the
  intent was broader; that would be a new plan, not a defect.
- **`PageActionsSheet`/`MatchDiffSheet` were not forced onto the `ComicFacts` pure formatter** —
  *no issue: deliberate* (see Stage 2's deviation note). Both already showed canonical wording with
  no live duplicate to fix, and both migrated onto the shared `ObjectSheetHeader` structurally in
  Stage 3 instead.
