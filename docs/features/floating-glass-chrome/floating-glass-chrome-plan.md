---
type: plan
feature: floating-glass-chrome
status: in-progress
tags:
  - type/plan
  - status/in-progress
  - feature/floating-glass-chrome
---

# Floating Glass Chrome — Plan

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] 1. `ui/designsystem/FloatingGlass.kt` — `FloatingGlassCircle` + `FloatingGlassPill`
- [x] 2. `seriesVolumeLabel` on `ReaderUiState` / `ReaderViewModel`
- [x] 3. `ReaderControlSurface` top cluster replaces the `TopAppBar`
- [x] 4. `PageTracker` bottom chrome — shipped 2026-07-16, deliberately diverging from this task
- [x] 5. `SeriesDetailScreenContent` haze source + swap
- [ ] 6. `LibraryScreenContent` pinned cluster — **still open**; Library has no back button so it fell
      outside the "every back-button screen" scope rule
- [x] 7. `MetadataMatchScreenContent` back button swap
- [x] 7a. `RecentlyAddedScreenContent`, `SeriesPageGridScreenContent`
- [x] 8. Tests & previews updated

## Context

Two rounds of visual exploration (see the shared artifact) landed on a direction: wherever the
app currently groups more than one control inside a single shared container — the reader's top
`TopAppBar` (back + page indicator + LTR toggle + overflow), the reader's bottom `PageTracker`
panel (numerals + "left" pill + grid icon + scrub rail), Series Detail's bare back/search icons —
each control should become its own independent floating glass piece instead. This is a direct
extension of the app's own stated rule, `YattaShapes.action = CircleShape` — *"if you can press
it, it's round"* — just applied to the container, not only the glyph inside it.

Alongside the shape change, the reader's page-count displays (`"5 / 24"`, both top and bottom)
are being replaced with the comic's identity — `"<Series> — Vol. XX"` — since knowing *where you
are in the series* is more useful chrome than a raw page position, and the app already has a
canonical way to compute that string (`ComicDisplayName.label`).

## Scope

**Included:**
- New shared `FloatingGlassCircle` / `FloatingGlassPill` composables in `ui/designsystem/`,
  built on the Haze recipe already in `ReaderControlSurface` (24dp blur, black @ 55%), with an
  optional `hazeState: HazeState?` — `null` renders a flat translucent fallback for screens with
  no meaningful backdrop to blur.
- Reader top chrome (`ReaderControlSurface.kt` / `TopBarContent`): the single `TopAppBar`
  fragments into 4 independent pieces — back (circle), series/volume label (pill, replaces the
  page-count title), direction toggle (pill), overflow menu (circle).
- Reader bottom chrome (`PageTracker.kt`): the numerals row fragments into 3 independent pieces
  (series/volume label pill, "X left" pill, grid-open circle); the scrub rail (horizontal or
  vertical track) becomes its **own** floating glass surface, still one continuous piece
  (it's a drag control, not a row of buttons), still hosting today's inline expand-to-grid.
- `ReaderUiState.Loaded.seriesVolumeLabel: String?`, populated in
  `ReaderViewModel.resolveNeighbours()` by reusing `ComicDisplayName.label()` — no new
  repository calls, since `resolveNeighbours()` already fetches the `Comic` row.
- Series Detail (`SeriesDetailScreenContent.kt`): first non-reader use of Haze — add a
  `HazeState` + tag the hero backdrop as a haze source; swap the two bare back/search icons for
  `FloatingGlassCircle`.
- Library (`LibraryScreenContent.kt`): its pinned cluster (`TopOverlay`) already renders as
  independent floating circles — just with a flat `Surface`. Add `HazeState` + a haze source on
  the cover-grid content, then swap the `Surface`s for `FloatingGlassCircle`. Layout unchanged.
- Metadata Match (`MetadataMatchScreenContent.kt`): its lone back icon adopts `FloatingGlassCircle`
  (`hazeState = null` — flat form content, nothing to blur); the title text moves beside it in a
  plain header row rather than a `TopAppBar`. (Metadata Edit's own back icon became moot when it
  was reworked into `MetadataEditSheet` — a dismissable sheet with a `Close` icon, not a
  back-stack screen — see [[polish-13-metadata-edit-sheet-design]].)
- Delete the dead `ReaderBottomBar` (confirmed unused outside its own file/preview) and split
  `PageTracker.kt` (756 lines) / `ReaderControlSurface.kt` (371 lines) as a consequence of already
  restructuring both — not a separate refactor pass.
- **Every remaining back-button screen, not just the ones with a shared-container problem**:
  `RecentlyAddedScreen`/`SeriesPageGridScreen` were originally scoped out (see the old Excluded
  entry below, kept struck through in spirit by removal) because their opaque titled `TopAppBar`
  doesn't have the "bare icons crammed into one bar" problem this plan set out to fix — but the
  actual decision, made after this plan's first pass, is that the floating-glass system is the
  app's *one* back-button convention going forward, not just a fix for bad cases. Both screens
  were converted to full-bleed content (`LazyVerticalGrid`/`PageThumbnailGrid` tagged as a haze
  source) with a `FloatingGlassCircle` back + `FloatingGlassPill` title floating over the top,
  mirroring the reader's top chrome rather than keeping a title row.

**Excluded:**
- The scrub rail's drag/gesture math, RTL anchoring, and commit-on-release behavior — untouched,
  only its container changes.
- The inline expand-to-thumbnail-grid mechanism — kept as-is, just re-homed onto the rail's own
  surface instead of the whole bottom panel (see Open Questions).
- `ScrubCard` (the live drag-feedback popup) — keeps showing the numeric page position. It's a
  live readout of where a drag will land, not a static identity label, so it's exempt from the
  series/volume swap.
- The Solid Ink / Cover-Seeded / Accent Ring alternate materials from the first exploration round
  — not being built now; Solid Ink's flat-fallback idea survives as the `hazeState = null` path.

## Approach

**Shared pieces.** One component family, two shapes: `FloatingGlassCircle(onClick,
contentDescription, hazeState, modifier) { icon }` (44dp, `CircleShape`) and
`FloatingGlassPill(hazeState, modifier) { content }` (40–44dp tall, `RoundedCornerShape(999.dp)`,
intrinsic width). Both use the exact existing glass recipe (`HazeStyle(blurRadius = 24.dp,
tints = [HazeTint(Color.Black.copy(alpha = 0.55f))])`) when `hazeState` is non-null, so a
fragmented cluster still reads as one material even though it's no longer one shape; when
`hazeState` is null they fall back to a flat `rgba(20,20,24,.55)`-ish surface with the same
border/shadow, for screens with nothing worth blurring behind them.

**Reader top chrome.** `TopBarContent`'s `TopAppBar` (which forces navigationIcon/title/actions
into one container) is replaced by a plain `Row` (`statusBarsPadding()`, `SpaceBetween`) holding
two child `Row`s — leading: circle + pill, trailing: pill + circle — wrapped in the same
`AnimatedVisibility` slide/fade `ReaderTopBar` already uses for chrome show/hide. The overflow
`DropdownMenu` keeps its existing anchor pattern, just reparented onto the new circle.

**Reader bottom chrome.** `NumeralsRow`'s `Row` fragments into 3 pieces the same way. The
horizontal/vertical track (plus `ScrubCard`) moves into its own floating glass strip below the
row, with a visible gap — internally still one surface, since a scrub rail is a single continuous
drag control, not a row of discrete buttons (this mirrors the plan's own principle: things that
share *one gesture* stay one piece; things that are *independently tappable* don't). The `content`
slot that today hosts the inline thumbnail grid (`PageSelector`'s expand/collapse) relocates onto
this rail surface so it keeps growing upward in place — the expand/collapse code path itself
is untouched, only which container it lives in.

**Identity label.** `resolveNeighbours()` already fetches the `Comic` row (for `previous`/`next`);
alongside `adjacent`, compute `ComicDisplayName.label(comic, comic.seriesName)` and publish it as
`seriesVolumeLabel`. This reuses the app's existing "what do we call this comic" convention rather
than inventing a second one — in the common case (a plain numbered volume) it already renders
exactly as `"<Series> — Vol. XX"`; when the filename carries a real distinct chapter title, it
shows that instead (a deliberate reuse, flagged below in case a literal forced format is wanted).
The pill's `contentDescription` still announces the numeric position (e.g. "Page 5 of 24") so
TalkBack users don't lose it. Whenever `seriesVolumeLabel` is null (DB miss — a comic opened
without a library record), both pills fall back to today's `"X / Y"` display.

**Series Detail / Library.** Neither currently sets up Haze — both get a `HazeState` and a
`.hazeSource()` tag on their existing backdrop content (`HeroBackdrop` for Series Detail, the
cover-grid `Box` for Library), then their icons/cluster switch to `FloatingGlassCircle`. Library's
layout is untouched — it already fragments correctly, it just gets the real material.

**Metadata Edit / Match.** Flat form content, no backdrop worth blurring — `FloatingGlassCircle`
with `hazeState = null` for shape consistency, skipping the Haze plumbing entirely.

**File hygiene.** `PageTracker.kt` and `ReaderControlSurface.kt` are already well past the
project's 300-line guideline; since this change already reorganizes both internally, split out
track/scrub-card code (`PageTrackerTrack.kt`) and drop the dead `ReaderBottomBar` + its now-unused
imports/preview as part of the same pass, rather than as a separate cleanup.

## Tasks

1. ✅ **`ui/designsystem/FloatingGlass.kt`** (new) — `FloatingGlassCircle` + `FloatingGlassPill`,
   reusing the existing Haze recipe; flat fallback when `hazeState == null`. Previews for both
   states.
2. ✅ **`ReaderUiState.kt` / `ReaderViewModel.kt`** — add `seriesVolumeLabel: String?`; populate it in
   `resolveNeighbours()` via `ComicDisplayName.label(comic, comic.seriesName)`; unit test the
   populated + null-fallback cases.
3. ✅ **`ReaderControlSurface.kt`** — replace `TopBarContent`'s `TopAppBar` with the 4-piece cluster;
   delete dead `ReaderBottomBar` + its preview + now-unused imports (`Slider`, etc.); split the
   file if still over budget after the cut.
4. ✅ **`PageTracker.kt`** — **shipped 2026-07-16, deliberately diverging from this task as
   written.** The slab became *one* floating `FloatingGlassPanel` (the "page dock") holding the
   rail plus the rail's own readouts, rather than 3 independent pills plus a separate rail strip.
   Rationale (user decision, after reviewing three costed directions — Fragment / Dock / Vanish):
   this task's own principle is that *things sharing one gesture stay one piece; things
   independently tappable don't*, and at the bottom only the grid button is tappable — the
   numerals and "X left" are readouts **of** the rail, so pills for them would float but never be
   pressed. The identity pill specified here was dropped: the top chrome already shows
   `seriesVolumeLabel` a screen-height above. The grid button moved **between** the two readouts
   (user directive) so the row reads position → jump → remaining, mirrored under RTL.
   `HorizontalTrack`/`VerticalTrack`/`ScrubCard` split to `PageTrackerTrack.kt` (382 + 418 lines —
   see the design doc on why not under 300). Preceded by a separate material fix: the glass tint
   was unanchored (see [[polish-15-reader-bottom-chrome-design]]).
5. ✅ **`SeriesDetailScreenContent.kt`** — add `HazeState` + `hazeSource` on the hero backdrop; swap
   the two bare icons for `FloatingGlassCircle`.
6. ⬜ **`LibraryScreenContent.kt`** — add `HazeState` + `hazeSource` on the cover-grid content; swap
   `TopOverlay`'s pinned-cluster `Surface`s for `FloatingGlassCircle` (same Row, same layout).
   **Still open** — Library has no back button so it fell outside the "every back-button screen"
   pass; its pinned cluster is still a flat `Surface`.
7. ✅ **`MetadataMatchScreenContent.kt`** — swapped the lone back `IconButton` for
   `FloatingGlassCircle` (`hazeState = null`); `MetadataEditScreenContent.kt` was superseded by
   `MetadataEditSheet` before this task ran, so it's out of scope (a sheet, not a back-stack
   screen).
7a. ✅ **`RecentlyAddedScreenContent.kt`, `SeriesPageGridScreenContent.kt`** (added after the initial
   pass — see the Scope note above) — both converted from an opaque `TopAppBar` to full-bleed
   content with a `FloatingGlassCircle` back + `FloatingGlassPill` title floating over the top.
8. ✅ **Tests & previews** — updated previews touched by the state/field change; `ReaderViewModelTest`
   covers `seriesVolumeLabel` population and its fallback path.
9. Run `ktlintFormat` / `ktlintCheck` / `assembleDebug` / `test` after each task above — don't
   batch them to the end.

## Dependencies

None — Haze is already a project dependency (`dev.chrisbanes.haze`), only its usage surface grows.

## Open questions

- ~~**Inline grid expansion vs. a separate overlay.**~~ **Resolved by Task 4 shipping as the
  dock**: the grid still grows in place, now out of the dock panel, so the question of "what shape
  does it grow out of" answered itself — the dock is a container, so nothing had to be re-homed.
- **Label format.** Reusing `ComicDisplayName.label()` means the pill occasionally shows a real
  chapter title instead of `"Series — Vol. XX"` (when the filename carries one). If the literal
  `"Series — Vol. XX"` format should always win regardless of filename, that's a smaller
  function (skip the "is this just a restatement" check) — flagging the choice rather than
  picking silently.
- **DB-miss fallback.** Confirming it's fine for both labels to silently fall back to the numeric
  `"X / Y"` display when a comic has no library record (rare — e.g. certain ad hoc opens), rather
  than hiding the label/showing a placeholder.

## Verification

- `assembleDebug`, `ktlintCheck`, and `test` green after every task, not just at the end.
- Manual, on device/emulator:
  - Open a comic from the library: top chrome shows 4 separate floating glass pieces with visible
    gaps (not one bar), reading `"<Series> — Vol. XX"` instead of `"5 / 24"`; same swap on the
    bottom row.
  - Drag the scrub rail: it still lands on the right page, and its live `ScrubCard` still shows the
    numeric page position throughout the drag (unchanged).
  - Tap the grid circle and drag-up-to-open: the rail surface still expands into the thumbnail
    grid and collapses correctly.
  - Repeat in RTL and Webtoon Vertical modes — vertical rail on the side still independent, numerals
    row still fragments the same way.
  - Open Series Detail and Library: back/search/pinned-cluster icons now show real backdrop blur
    over cover art, not a flat tint.
  - Open Metadata Edit: back button matches the same shape/size with no blur (nothing to blur).
  - TalkBack: confirm the top/bottom labels still announce numeric page position via
    `contentDescription` even though the visible text is the series/volume identity.
