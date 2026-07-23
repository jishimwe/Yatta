---
type: plan
feature: modal-grammar
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/modal-grammar
---

# Modal Grammar — Plan

> The cross-surface pass [[polish-18-modal-content-plan]] could not do from inside one sheet at a
> time. polish-18 fixed each modal's *contents*; this fixes what the modals disagree about with
> **each other**. Siblings: [[unified-modals-plan]] (the material), [[anchored-modals-plan]] (the
> geometry), [[polish-18-modal-content-plan]] (per-surface content).
> Study artifact (all six surfaces drawn side by side, nine findings, rejected options):
> https://claude.ai/code/artifact/9b43f0ef-53fa-4787-9928-92cc8510a020

## Context

The app has six live modal surfaces. Audited against `57b929f`:

| Surface | Subject | Shell |
|---|---|---|
| `ComicSheet` | one comic | `YattaBottomSheet` + a bespoke header |
| `CoverActionsSheet` | one series | `YattaActionSheet` |
| `PageActionsSheet` | one page | `YattaActionSheet` |
| `ManageLibrariesSheet` | the watched roots | `YattaActionSheet` |
| `MetadataMatchSheetContent` | a task about a series | `YattaActionSheet` |
| `MatchDiffSheet` | one volume's diff | `YattaActionSheet` |

(`YattaDialog`/`GlassDialog` survive with no callers since polish-18 retired the last one.)

Each was polished on its own and is internally coherent. Read as a set, they are not:

1. **Two header languages for one gesture.** Long-press a series on the library grid, then a volume
   on series detail: 72 dp of cover vs 40, `headlineSmall` vs `titleMedium`, a seed wash vs none, a
   ✕ vs nothing. `ComicSheetHeader` (`ui/comic/ComicSheetContent.kt:316`) and `SheetHeader`
   (`ui/designsystem/YattaBottomSheet.kt:180`) were never reconciled.
2. **The series has no sheet of its own.** The comic was promoted to a feature package (VM, state,
   nine files) by [[unified-modals-plan]]; the series is still a *domain-agnostic shell fed by the
   caller* — its identity is `SeriesInfoDetail`, a private composable at
   `ui/library/LibraryScreenContent.kt:513`, passed in as a `detail` lambda. That asymmetry is the
   root cause of most of the rest: no series edit, no progress bar, and none of the author / artist /
   demographic / genre data `series.fetched_json` → `SeriesMetadata` already holds.
3. **One fact, three phrasings.** A series reads "4 read · 12 volumes" in its sheet,
   "12 issues · Ongoing" + "4 of 12 read" in its detail hero, "12 volumes · unmatched" in the match
   sheet — three orders, three subsets, and three string resources
   (`cover_actions_completed_count`, `series_info_read_count`, `library_volume_count_badge`).
4. **Five of six sheets have no visible close on tablet.** The shared `SheetHeader` draws no ✕. A
   phone's drag handle covers for it; `AnchoredGlassSheet` deliberately has neither handle nor scrim,
   so on the tablet this app is built for there is *no* dismiss affordance. Diagnosed twice already
   (during `fd79937` and `57b929f`), still open.
5. **Divergent action vocabularies.** Comic tray: mark read/unread, set series cover, convert.
   Series tray: mark read/unread, match metadata, open series, rescan. One verb overlaps. A comic
   can't reach the match flow that owns its metadata and can't open its series — which matters most
   from the reader, where the sheet is otherwise a dead end.
6. **The retired spinner still ships.** `CircularProgressIndicator` at
   `ui/metadata/MatchDiffSheet.kt:74` — retired by name in [[design-language-plan]] §6, purged from
   its sibling `MetadataMatchSheetContent` by polish-18 task 25, alive in the same flow.
7. **The object/task split is real and written down nowhere.** `57b929f` deliberately skipped
   `ManageLibrariesSheet` and the match sheets — correct (a management list has no single primary;
   a search flow's results *are* its actions) — but that judgement lives only in a commit message,
   so the next pass re-litigates it.

## Scope

**Included:**

- A close affordance on the shared header, inherited by all five sheets that lack one.
- Pure `SeriesFacts` / `ComicFacts` formatters in `model/`, adopted by every surface that states
  those facts (sheets *and* `SeriesHeader`), collapsing the duplicate string resources.
- Two shared headers — `ObjectSheetHeader`, `TaskPanelHeader` — replacing `ComicSheetHeader` and
  `SheetHeader`; all six surfaces migrate.
- `CoverProgress` as the single progress bar in modals (retires the raw `LinearProgressIndicator` in
  `ComicSheetViewSections`; gives the series sheet the bar it lacks).
- The action-parity table below, applied.
- `MatchDiffSheet`'s spinner → skeleton.
- `SeriesSheet` (Option B) — the series promoted to a real sheet, view mode.
- The two families written into [[design-language-plan]], beside the six-rule motion grammar.

**Excluded:**

- **Panel geometry, anchoring, entry motion** — [[anchored-modals-plan]]. This plan changes what is
  *inside* the panel and the shared header's slots; it moves no panel.
- **Series-level *edit* mode.** Deciding where a series-level field write lands (the Room row alone,
  or every volume's `ComicInfo.xml` via the existing `MetadataWriteWorker`) is a data-layer decision
  worth its own plan. View mode ships here; edit follows.
- **Per-comic rescan.** `ScanRepository.startScan` is per-*root*; there is no per-comic entry point
  and inventing one for a tray row is out of scope. The parity table records it as a deliberate gap.
- **Remove from library.** Still [[library-power-plan]]'s durable removal — no placeholder rows.
- **The reader's own spinners** (`ReaderPage`, `ReaderScreenContent`) — a page that hasn't decoded is
  a different problem from a modal that hasn't loaded. Rule 5 is scoped to modals.

## Approach

**Two families, named.** The unification is *not* "make all six look alike" — two of them shouldn't.

- **Object sheets** — `ComicSheet`, `SeriesSheet`, `PageActionsSheet`. Opened by long-pressing a
  thing; answer *what is this · how far am I · what can I do to it*. Contract: seed wash → art →
  eyebrow / name / facts → progress → prose+chips → **one** seeded primary → one `SheetTray` of
  labelled in-app verbs → optional quiet glyph cluster for OS hand-offs → always a ✕.
- **Task panels** — `ManageLibrariesSheet`, `MetadataMatchSheetContent`, `MatchDiffSheet`. Opened
  from a control; answer *do this job*. Contract: task title (sentence case, no wash) → optional
  40 dp subject strip when the task is about one object → the work surface (list / field / results /
  diff) → the panel's own controls carry the emphasis; **no** imported primary, **no** tray →
  skeletons, never a spinner → always a ✕.

This is the existing `57b929f` instinct, promoted from a commit message to a rule.

**Five rules.** (1) One header per family, in `designsystem/`. (2) Facts come from one pure
formatter. (3) Progress is `CoverProgress`. (4) Every verb is a decision — the parity table. (5) A
modal never spins.

**Six independently shippable stages**, cheapest-and-safest first, each attributable on its own.

### Action parity (rule 4, decided)

| Verb | Comic | Series | Page | Note |
|---|---|---|---|---|
| Read / Continue | ships | ships | — | you're already in the page |
| Mark read / unread | ships | ships | — | not a page-level concept |
| Set as cover | series cover | — | comic cover | each sets the cover one level up |
| Edit metadata | ships | **deferred** | — | series write path is its own plan (see Excluded) |
| Match metadata | **add** | ships | — | routes to the comic's own series — one hop, no new flow |
| Open series | **add** | — | via Comic info | fixes the reader's dead end |
| Rescan | deliberate gap | ships | — | no per-comic scan entry point exists |
| Convert to CBZ | ships | — | — | per-file operation |
| Share · show in files | 2 glyphs | — | 3 glyphs | a series has no single file — a real absence |
| Comic info | — | — | ships | anchored chain into `ComicSheet` |
| Remove from library | — | — | — | [[library-power-plan]]; no placeholders |

## Tasks

### Stage 1 — The close *(one file, five sheets inherit)*

1. Add a close slot to `SheetHeader` (`ui/designsystem/YattaBottomSheet.kt:180`) — a
   `SheetIconButton(YattaIcons.Close)` trailing the title column, matching `ComicSheet`'s existing
   one so the two headers already agree before they merge in stage 3.
2. Thread it from `YattaActionSheet` through `modalDismiss(onDismiss)` so it closes *through* the
   exit animation, not around it (see `LocalModalDismissRequest`).
3. Verify on the anchored/tablet panel specifically — the case with no drag handle and no scrim.

### Stage 2 — One source of truth for facts *(no visual change beyond consistency)*

4. `model/SeriesFacts.kt` — pure, returns the ordered fact strings for a `Series` (volume count,
   completed count, matched state, status, direction). Unit-tested; no Compose.
5. `model/ComicFacts.kt` — same for `ComicWithProgress` (format, page count, volume label, progress).
6. Adopt in `SeriesInfoDetail`, `MetadataMatchSheetContent`'s header, `MatchDiffSheet`'s header,
   `ComicSheetHeader`, `PageActionsSheet`'s header **and** `SeriesHeader`
   (`ui/library/SeriesDetailHeader.kt`) — the hero is the loudest disagreeing voice, so leaving it
   out would leave finding 3 half-fixed.
7. Collapse `cover_actions_completed_count` / `series_info_read_count` into one resource; delete the
   loser.

### Stage 3 — The two headers

8. `designsystem/ObjectSheetHeader.kt` — seed wash, art (one size), eyebrow / name / facts,
   progress line + `CoverProgress`, trailing glyph row (hand-offs · edit · close). Extracted from
   `ComicSheetHeader`, which is already the more complete of the two.
9. `designsystem/TaskPanelHeader.kt` — title, optional subject strip, close. Extracted from
   `SheetHeader`.
10. Migrate all six surfaces. `ComicSheet` keeps its title FLIP by passing the name slot as content.
11. Replace `ComicSheetProgressRow`'s `LinearProgressIndicator` with `CoverProgress`
    (`ui/comic/ComicSheetViewSections.kt:135`) — rule 3, and it is what [[design-language-plan]] §6
    already specifies.
12. Delete `SheetHeader`'s ad-hoc use from `YattaActionSheet` once every caller is on one of the two.

### Stage 4 — Verbs, emphasis, and the spinner

13. Add `Match metadata` and `Open series` to `comicSheetActions` (`ui/comic/ComicSheetActionRow.kt`)
    — both as caller-supplied navigation callbacks, like `onRead`, since the sheet has three entry
    points and the reader's are the ones that need them.
14. `ManageLibrariesSheet`: "Add folder" becomes the panel's emphatic action rather than its faintest
    row (`ui/library/ManageLibrariesSheet.kt:99`) — a task panel's own control, per the family
    contract, not an imported seeded primary.
15. `MatchDiffSheet`: spinner → field-shaped skeleton, matching `MetadataSearchResultSkeleton`
    (`ui/metadata/MatchDiffSheet.kt:74`). Rule 5.
16. `MatchDiffSheet`: either make the lock glyph tappable or mark it unmistakably as read-only — it
    currently renders a control whose actual toggle lives on the tile behind the sheet.

### Stage 5 — `SeriesSheet` (Option B)

17. `ui/series/SeriesSheet.kt` + `SeriesSheetViewModel` — assisted-injected on `seriesId`, mirroring
    `ComicSheet`'s shape exactly.
18. View mode reads `series.fetched_json` → `SeriesMetadata` via the existing
    `LibraryRepository` accessor (~L141) and the `ComicDetailLoader` decode pattern: author, artist,
    demographic, genres, year — none of which the series can show today.
19. Port the series verbs; adopt `ObjectSheetHeader` + `CoverProgress`.
20. Retire `CoverActionsSheet` and `SeriesInfoDetail`. `comicCoverActions()` is already dead (no
    caller since the comic case moved to `ComicSheet`) — delete it in the same pass.

### Stage 6 — Write the rule down

21. Add the two families to [[design-language-plan]] §6, beside the six-rule motion grammar, so the
    next pass inherits the decision instead of re-deriving it.
22. Design doc: `docs/features/modal-grammar/modal-grammar-design.md`.

## Open questions

- **Stage 5 vs. a smaller Option A.** Option A (keep `CoverActionsSheet`; adopt only the header,
  facts, `CoverProgress`, close) is roughly a quarter of the work and leaves the series unable to
  show what the database already knows about it. Recommendation is B; A is a legitimate stop-line if
  the pass needs to be smaller.
- **Series edit's write path.** Room row only (fast, but the series' name/summary then disagrees with
  every `ComicInfo.xml` on disk) or a `MetadataWriteWorker` batch across volumes (correct, slow,
  rewrites every archive). Deferred out of this plan — but the answer shapes whether `SeriesSheet`
  gets an edit mode at all.
- **Object-sheet art size.** Unifying on `ComicSheet`'s 72 dp makes the series/page headers taller;
  unifying on 40 dp shrinks the comic sheet's most recognisable element. 72 dp is the recommendation
  (the sheet opens over a grid of near-identical spines — `SheetCover`'s own KDoc makes this
  argument), but it is a visual call worth seeing on the device first.
- **Task-panel close vs. the anchored panel's "focus via blur".** Adding a ✕ to a panel that
  deliberately has no scrim is the fix, but it is also the first chrome that panel has ever drawn —
  confirm it doesn't fight the anchored presentation.

## Verification

- `assembleDebug`, `test`, `ktlintCheck` green after **each** stage.
- New unit tests: `SeriesFacts` / `ComicFacts` formatting for every progress and match state;
  `comicSheetActions` includes the two new verbs; `seriesSheetActions` parity with the table.
- Existing `ComicSheetViewModelTest`, `MetadataMatchViewModel`, `LibrarySelectorsTest` stay green.
- **Manual, on the tablet** — several prior modal passes are still device-unverified, so none of
  this is optional:
  - Every sheet, on the anchored panel, closes from a visible control (stage 1).
  - A series states the same facts in its sheet, its detail hero, and the match panel (stage 2).
  - Long-press a series, then a volume: one header language, one cover size, one title weight
    (stage 3).
  - From the reader: Comic info → Open series actually leaves the reader (stage 4).
  - The diff sheet loads without a spinner (stage 4).
  - A matched series shows author / artist / genres it has never shown before (stage 5).