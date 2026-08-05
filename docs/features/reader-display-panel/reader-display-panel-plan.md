---
type: plan
feature: reader-display-panel
status: superseded
tags:
  - type/plan
  - status/superseded
  - feature/reader-display-panel
---

# Reader Display Panel — Plan

> ⚠️ **Superseded 2026-08-05 by [[reader-display-panel-design]].** The plan's *frame* was right — an
> anchored task panel opened from ⋮ — but its **anatomy was the thing that kept reading as a
> settings screen**: a group label above each control, stacked full-width. The shipped panel deletes
> the captions instead (the selected segment of a `GlassSegmentedControl` carries its own word), has
> no title, and is sized to its content.
>
> Ignore: the 2×2 `GlassChoiceChip` mode grid (task 1), `SheetGroupLabel` above each section
> (task 2), the `YattaActionSheet` shell and `maxHeightFraction` (task 3), the direction mirror
> (task 15) and `reader_toggle_semantics` (task 16) — all deleted.
>
> Still true and carried forward: the §Context diagnosis of the old `DropdownMenu`; all three traps
> in §"Traps found while reviewing this plan"; filters one level down in `PageFilterPanel`; ⋮ as the
> entry point supplying the anchor; both `LoadedReader` guard lists naming any new flag.

## Context

The reader has two menus two taps apart that share no vocabulary.

`PageActionsSheet` (long-press a page) is a full object sheet on the app's modal grammar:
`ObjectSheetHeader`, 72 dp art, live glass, an anchored container transform from the press point,
✕ / drag / predictive back through `modalDismiss`.

`ReaderOverflowMenu` (the ⋮ button) is a stock Material `DropdownMenu` that predates the grammar —
**the only modal in the app that bypasses `GlassModalHost` entirely**. Concretely, it differs on:

| Trait | Overflow menu today | Every other modal |
| --- | --- | --- |
| Host | `DropdownMenu`, its own window | `GlassSheet` pushed onto `GlassModalController` |
| Material | Opaque `surfaceContainer` + Material elevation | Live Haze glass, `GlassBorderColor` hairline |
| Shape | Material's small default radius | `YattaShapes.sheet` (28 dp) |
| Motion | Material's scale-in; no exit choreography | Anchored container transform, `Motion.spatial` |
| Ways out | Tap outside, and nothing else | Scrim tap, drag, predictive back, ✕ that plays the exit |
| Group labels | `DropdownMenuItem(enabled = false)` in orange `labelSmall` — data wearing an action's clothes | `TaskPanelHeader` title + `titleMedium` group labels |
| Selected state | A literal `Text("✓")` | `YattaSlidingPillToggle` / `YattaIcons` glyphs |
| Family | None | Object sheet or task panel, never mixed (design-language §6) |

It also already computes a `ModalAnchor` — but only to hand it to the sheets it opens. It gives its
children the motion it doesn't have itself.

Behind the styling sits the real seam: **"how is this page shown?" is answered in three places** —
the top bar's direction pill, the overflow menu (mode + fit), and `FilterSheet` two hops away — with
a fourth (the app-wide direction default) correctly living in `SettingsSheet`.

This plan implements **Option B** of the 4-Aug alignment study: one anchored **Display** task panel
that owns mode, fit, auto-crop and filters, leaving `PageActionsSheet` as the reader's one object
sheet. Reader modals go 3 → 2; homes for display state go 3 → 1.

## Scope

**Included:**
- A new `ReaderDisplayPanel` (task-panel family) opened from the ⋮ button, anchored to it.
- Reading mode as a 2×2 selectable-chip group; fit mode as a four-up `YattaSlidingPillToggle`.
- Auto-crop promoted out of the filter list to sit next to Fit — it is a framing decision, not a
  color one.
- Reading direction **mirrored** into the panel (the top-bar pill stays; one event, two surfaces).
- `FilterSheetContent` folded into the panel as its Filters section; the standalone filter sheet and
  its `onOpenFilters` plumbing retired.
- A "Page actions…" tray row with a chained anchor — the only discoverable, keyboard-reachable route
  to `PageActionsSheet`.
- `ReaderOverflowMenu.kt` deleted.
- New `GlassChoiceChip` in `designsystem/`; new/renamed strings; previews + golden re-record.
- One shared `SheetGroupLabel` extracted from `SettingsSheetContent`'s private copy — the only file
  outside `ui/reader/` + `ui/designsystem/` this plan touches, and it changes one line there.

**Excluded:**
- `PageActionsSheet` itself — it is already family-correct; no changes beyond continuing to receive
  a chained anchor.
- `ReaderViewModel`, `ReaderUiState`, `ReaderEvent`, Room, DataStore. **Every control in the panel
  already has an event** (`SetReadingMode`, `SetFitMode`, `SetDirection`, `SetFilter`,
  `ResetFilter`, `SaveFilterAsDefault`). This is a chrome-only change.
- The app-wide default reading direction — stays in `SettingsSheet`, not mirrored here.
- The compact-width scrim opt-out on `GlassSheet` (see Open questions — decided on device evidence,
  not up front, because it touches a shared component).
- Keyboard shortcuts for mode/fit (`ReaderKeyAction` is untouched).

## Approach

**Task panel, not object sheet.** The panel answers *do this job* (adjust how the page is shown),
not *what is this thing* — so it takes `YattaActionSheet` → `TaskPanelHeader`, and its emphasis
controls are `YattaTonalButton`s, never a seeded primary. That is design-language §6's contract, and
it is what keeps the two reader modals legibly *different* rather than identically styled: the page
sheet is about a page, the display panel is about a job.

**Anchored, so muscle memory survives.** `GlassSheet` routes to `AnchoredGlassSheet` on any
non-compact window, so on the tablet the panel lands roughly where the dropdown does today, drawing
no scrim — which is also what makes live filter preview work (you watch the page change while
dragging a slider). At compact width it degrades to the edge bottom sheet with the standard 50%
scrim.

**Ship Stage 1 before Stage 2.** Stages 1 and 2 are separately shippable and separately revertible.
If the folded-in panel reads too tall at phone width on device, stopping after Stage 1 still lands
both menus in their proper family with the dropdown deleted — Option A of the study, which was
always the safe subset of B rather than a different design.

### Traps found while reviewing this plan against the code

Three things that look like free choices and are not. Each is written into the tasks below; they are
restated here so nobody "simplifies" them back out later.

- **The height cap compounds.** `AnchoredGlassSheet` already measures its content at
  `ANCHORED_SHEET_MAX_HEIGHT_FRACTION = 0.7f` of the window, so a `YattaActionSheet`
  `maxHeightFraction` multiplies *that*, not the window. A plausible-looking `0.7f` yields 49 % of
  the screen on the tablet — far too short for mode + fit + filters. `MetadataMatchSheetContent`
  already hit this and passes `0.92f`; the panel matches it, for 64 % on the anchored path and 92 %
  on the compact one.
- **Two hand-maintained guard lists in `LoadedReader` have already drifted.** Both the 3-second
  chrome auto-hide `LaunchedEffect` and the `PredictiveBackHandler`'s `enabled` expression name
  `gridExpanded` and `pageActionsIndex` — and **neither names `showFilters` or `showComicInfo`**.
  So today, opening the filter sheet does not suspend the chrome auto-hide, and the back-guard
  asymmetry means the existing comment ("disabled while grid or page-actions sheet is open so system
  back can dismiss them instead") either doesn't hold for the filter sheet or was never needed.
  The panel must join both lists, and the pre-existing gap gets checked on device rather than
  assumed benign.
- **The anchor must be read before the panel dismisses.** A row that closes the panel and opens
  another modal has to call `modalController.anchorFor(key)` *first* — once the exit starts, the
  row's bounds are gone. `PageActionsSheet`'s "Comic info…" row is the precedent: `onOpenComicInfo(…)`
  then `dismiss()`, never the reverse. Rows also close through `modalDismiss(onDismiss)`, never the
  raw `onDismiss`, so the exit animation plays.

**A new chip, not a tappable `GlassChip`.** `GlassChip` is documented as a *fact* chip — a metadata
pill inside a sheet's fact row. Adding `selected`/`onClick` to it would make facts look tappable,
the exact "data wearing an action's clothes" trap `YattaActionSheet`'s own KDoc calls out (and the
trap the overflow menu's disabled header rows fall into today). A sibling `GlassChoiceChip` keeps
the two meanings apart.

**Why chips for mode and a pill for fit.** `YattaSlidingPillToggle` divides its width evenly, so
four options at ~320 dp panel width give each ~76 dp — fine for "Width / Height / Screen / Smart",
hopeless for "Continuous horizontal". Mode gets a 2×2 chip grid where labels can breathe; fit keeps
the pill (and matches `SettingsSheet`, which already uses the pill for reading direction).

## Tasks

### Stage 1 — the panel replaces the dropdown

1. **`ui/designsystem/GlassChoiceChip.kt`** — selectable chip: label, optional leading
   `YattaIcons.Check` when selected, `YattaShapes.chip`, `GlassBorderColor` hairline unselected /
   primary-tinted fill + border selected, `Modifier.selectable(role = Role.RadioButton)` so TalkBack
   announces the choice (replacing what the `Text("✓")` conveyed visually and nothing conveyed
   semantically). Min height 48 dp per the `YattaShapes.action` touch-target rule. `@Preview` for
   both states.
2. **`ui/designsystem/SheetGroupLabel.kt`** — extract `SettingsSheetContent`'s private
   `SettingsSectionHeader` (`titleMedium` in `GlassContentColor`, `Spacing.lg`/`Spacing.sm` padding)
   and point both it and the new panel at the shared one. *Scope note:* this edits one line in
   `SettingsSheetContent`; the alternative is a third private copy of the same six lines, which is
   how the app ended up with two disagreeing sheet headers before modal-grammar.
3. **`ui/reader/ReaderDisplayPanel.kt`** — `YattaActionSheet(title = reader_display_title,
   anchor = …, maxHeightFraction = 0.92f)` hosting `ReaderDisplayPanelContent`. Entry composable
   only; no ViewModel (state and `onEvent` are already hoisted by `LoadedReader`, exactly as
   `FilterSheet`/`PageActionsSheet` do today). **0.92, not 0.7** — see the compounding trap above;
   put the reason in a comment beside the constant, not just here.
4. **`ui/reader/ReaderDisplayPanelContent.kt`** — the testable content composable:
   `state: ReaderUiState.Loaded`, `onEvent: (ReaderEvent) -> Unit`,
   `onOpenPageActions: (ModalAnchor?) -> Unit`. Sections in order: Reading mode (2×2 chips) → Fit
   (pill) → Auto-crop row → [Filters, Stage 2] → `SheetTray` with "Page actions…". The body column
   is `Modifier.weight(1f, fill = false).verticalScroll(…)` so `maxHeightFraction` caps rather than
   pushes the panel off-screen — the recipe `ComicSheetContent`/`MetadataMatchSheetContent` already
   use. Move `readerModeName`/`readerFitModeName` here from the deleted menu file (nothing else
   calls them). The "Page actions…" row carries `Modifier.modalAnchor(key)` and, on click, reads
   `anchorFor(key)` **before** calling `modalDismiss(onDismiss)` — the ordering trap above.
5. **Strings** — new `reader_display_title` ("Display"); `reader_menu_fit` value "Fit mode" → "Fit"
   (the group label now sits above a pill, not a list); new short pill faces
   `reader_fit_width_short`…`reader_fit_smart_short` ("Width", "Height", "Screen", "Smart") with the
   existing full strings kept for the toggle's `contentDescription`; `reader_menu_mode` and
   `reader_page_actions_open` ("Page actions") unchanged and reused. `reader_menu_more` — the ⋮
   button's content description, currently "More" — becomes `reader_display_open`
   ("Display options"): it names a menu that will no longer exist, and it is the only thing TalkBack
   says about the control that opens the panel.
6. **`ReaderTopBar`** — the ⋮ button calls `onOpenDisplay(modalController.anchorFor(key))`; delete
   `menuExpanded`, the wrapping `Box`, and the `ReaderOverflowMenu` call. **Delete
   `ui/reader/ReaderOverflowMenu.kt`.** `requireGlassModalController()` stays where it is — the
   `modalAnchor` modifier still needs it during composition, and the `@Preview` still needs its
   `GlassModalHost` wrapper for the same reason.
7. **`ReaderScreenContent` / `LoadedReader`** — rename `showFilters`/`filtersAnchor` →
   `showDisplay`/`displayAnchor`; host `ReaderDisplayPanel` where `FilterSheet` was; supply
   `onOpenPageActions = { anchor -> gestureState.showPageActions(state.currentPage, anchor) }`
   (an explicit callback from the owner of `gestureState`, rather than the panel reaching for
   `LocalReaderGestureState` the way the dropdown did).
8. **Both guard lists** — add `!showDisplay` to the 3-second chrome auto-hide `LaunchedEffect`
   *and* to the `PredictiveBackHandler`'s `enabled` expression. Without the first, the top bar hides
   under an open panel and leaves it anchored to a button that is no longer on screen. The second is
   the drift noted above: `showFilters`/`showComicInfo` are in neither list today, so whether back
   currently dismisses an open filter sheet or recedes the whole reader is unverified — task 25
   checks it on device, and if it is a real bug the fix lands here, in one line, for all four flags.
9. `assembleDebug` + `ktlintCheck`. **Commit.**

### Stage 2 — fold the filters in

10. **Rename `ui/reader/FilterSheet.kt` → `ui/reader/PageFilterSection.kt`**; delete the `FilterSheet`
    shell; `FilterSheetContent` → `PageFilterSection`; keep the private `FilterSliderRow` /
    `FilterToggleRow` composables. The old name would be a lie once it is no longer a sheet.
    `ReaderScreenContent` is its only caller, so the blast radius is one call site.
11. Remove the auto-crop toggle from that section (it moved next to Fit in task 4) and call
    `PageFilterSection` from `ReaderDisplayPanelContent` under a "Filters" group label.
12. **Scope the two buttons.** Reset / save-as-default move *inside* the Filters section, and
    `filter_save_as_default` changes from "Set as default for all comics" to "Use these filters for
    all comics" — in a panel that also holds mode and fit, the old wording now reads as if it
    applies to everything. `filter_reset` ("Reset filters") is already scoped; unchanged.
13. Delete the `onOpenFilters` parameter from `ReaderTopBar` and the strings `reader_filters_open`
    and `reader_filters_title` (both lose their only caller).
14. `assembleDebug` + `ktlintCheck`. **Commit.**

### Stage 3 — direction mirror, semantics, line cap

15. **Direction row** — `YattaSlidingPillToggle(Ltr/Rtl)` writing `ReaderEvent.SetDirection`, placed
    in the Reading-mode group, **hidden in `WebtoonVertical`** exactly as the top-bar pill already
    gates itself. The top-bar pill stays: it is the one display control worth a single tap mid-page.
16. **Semantics** — `contentDescription` on both sliding toggles built from the group label + the
    full option name (new `reader_toggle_semantics` format string); chips carry `selected` state via
    task 1's `selectable`.
17. **Mode pinning** — verify a panel pick sends `SetReadingMode(mode)` with the default
    `auto = false` so it pins, and `resolveReadingMode`'s window-driven `LaunchedEffect` then leaves
    it alone. This is existing behaviour inherited from the menu; it needs an explicit check because
    a regression here silently reverts the user's choice on the next resize.
18. **Line cap** — if `ReaderDisplayPanelContent.kt` passes 300 lines, split the section composables
    into `ReaderDisplayPanelSections.kt` (precedent: `SeriesDetailScreenContent`'s 585-line split).
19. `assembleDebug` + `ktlintCheck` + `test`. **Commit.**

### Stage 4 — previews, goldens, checks

20. **`@Preview`s** on the content composable: tablet width with filters expanded, phone width,
    webtoon mode (direction row absent). These join the generated preview sweep automatically —
    no hand-written golden test class needed. Each must wrap in `GlassModalHost`, like
    `ReaderTopBarPreview` does: the tray row's `modalAnchor` reaches
    `requireGlassModalController()` during composition and throws without a host.
21. **Record goldens in CI only** (`record-goldens.yml` dispatch), per the standing rule that a
    locally-recorded golden fails verification on the runner. Note: `FilterSheetContentPreview` has
    **no committed golden today** (the preview postdates the last record run), so the Stage 2 rename
    orphans no PNG. `ReaderTopBarPreview`'s golden may shift if removing the wrapping `Box` changes
    layout — expect a re-record there.
22. Full gate: `ktlintFormat` → `ktlintCheck` → `assembleDebug` → `test` → `verifyRoborazzi`.

### Stage 5 — device pass, then docs

23. **Tab S11 matrix**: panel opens anchored to the ⋮ button and returns there on close; ✕ / drag /
    predictive back all exit through the animation; panel height with filters expanded; live filter
    preview visible with no scrim; mode pick survives a rotate (task 17); webtoon hides the direction
    row; "Page actions…" chains anchor→sheet; RTL comic renders the panel correctly. **Plus the
    drift check from task 8**: with the panel open, does system back close the panel or recede the
    reader? Then the same question for the comic sheet, which is in neither guard list today.
24. **Compact-width pass** (phone / split-screen window): bottom-sheet presentation, body scrolls
    inside the 0.92 ceiling, and how badly the 50 % scrim hurts filter adjustment — this is the
    evidence that decides Open question 1.
25. **Docs**: design-language §6's modal-grammar family lists (`ReaderDisplayPanel` in, `FilterSheet`
    out) and §9's code-mapping table row; write
    `docs/features/reader-display-panel/reader-display-panel-design.md`; add a Done entry to
    `CLAUDE.md`.

## Open questions

1. **Scrim opt-out at compact width.** The anchored (tablet) presentation draws no scrim, so B's live
   filter preview works there; the compact bottom sheet draws 50% black over the very page being
   adjusted. An opt-out flag on `GlassSheet` would fix it — but that is a shared component every
   modal in the app rides, so I would rather see task 24's evidence first than change it
   speculatively. **Deferred to Stage 5, not blocking.**
2. **"Use these filters for all comics"** (task 12) — confirm the rewording, or keep the current
   wording and instead rely on the Filters group label for scope. My call: reword; a global write is
   the one action in the panel that can't be undone by looking at it.
3. **A route to app settings from the panel?** e.g. a quiet "Reading defaults…" row. My call: no —
   the panel is per-comic and the reader is immersive; sending someone to app-wide settings from
   inside a comic is a bigger context switch than the panel is worth. Raised because the panel is now
   the obvious place someone would look for it.

## Verification

- `assembleDebug` succeeds after every stage; `ktlintCheck` clean.
- `test` passes — no new unit tests are expected: the panel is presentational and adds no pure logic
  (`readerModeName`/`readerFitModeName` are `@Composable` and untestable from the `test` source set,
  which is why the codebase pairs them with previews rather than JUnit). `ReaderViewModelTest` and
  the filter tests must stay green untouched — if either needs editing, the change has exceeded the
  chrome-only scope stated above. **One trigger to reconsider:** if section gating grows past the
  single `readingMode != WebtoonVertical` condition in task 15, extract a pure
  `readerDisplaySections(state)` predicate and test it — the codebase's own split
  (`comicSheetReadState` beside `comicSheetReadLabel`) exists for exactly that case.
- `verifyRoborazzi` passes after the CI record dispatch; the diff should show new panel previews,
  a renamed filter preview, and (possibly) a re-recorded `ReaderTopBarPreview`, and nothing else.
- **Manual, on the Tab S11** (task 23) and **at compact width** (task 24), against a real library
  comic — not a preview: the last three passes that skipped a device check each shipped a real
  layout bug that only a device surfaced.
- **Not verifiable before the device pass, stated so it isn't mistaken for settled:** whether the
  0.92 ceiling is generous enough with filters expanded, and whether system back reaches the panel
  (task 8's guard drift). Both are behaviour a preview cannot show.
