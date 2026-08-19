---
type: design
feature: polish-17-utility-surfaces
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/polish-17-utility-surfaces
  - polish-backlog
---

# Utility Surfaces — Design

## Overview

The app's *utility* surfaces — the modals, the metadata editor, the metadata-retrieval flow — had
drifted away from the language the rest of Yatta speaks. This pass brought them back, in three groups:

| | Was | Is |
|---|---|---|
| **A · material** | M3 `TextField`: `surfaceContainerHighest` slab, 4dp top-only radius, indicator underline | `YattaField` — `surfaceVariant`, `YattaShapes.card`, accent focus ring, no underline |
| **F · sheets** | Identity described *inside* the action list (an "Info" row with an empty `onClick`) | `YattaActionSheet` has a header: art, title, quiet detail — then actions that all do something |
| **D+E · the flow** | A nav destination: full-screen search, then 27 checkbox rows describing 27 covers | A sheet over series detail, then **match mode on the covers themselves** |

Shipped in 9 commits (`a3e6657` … `4fd0fb0`), trunk-based on `master`.

## The bug that started it

`YattaTheme` wrapped `content` in `MaterialTheme` and nothing else. **A `MaterialTheme` provides no
container**, so `LocalContentColor` kept Compose's default — `Color.Black` — and any screen without
its own `Surface`/`Scaffold` root painted every un-colored `Text` black on the near-black canvas.
`MetadataMatchScreen`'s titles were invisible; its hardcoded-`onSurfaceVariant` subtitles rendered
fine, which is what made it look like a styling quirk rather than a theme bug.

Fixed in the theme, not the screen: `Surface(color = colorScheme.background)` supplies
`contentColorFor(background)` = `onBackground`, which is the actual repair. Sheets had escaped it
because `ModalBottomSheet` derives `contentColor` from its container — so the symptom only ever
showed on nav destinations, which is exactly why a per-screen fix would have left the next screen to
rediscover it.

## What was built

**`YattaField`** (`ui/designsystem/`) — the app's one text field. Container material, per
[[unified-controls-plan]]'s "one rule, two materials". Sentence-case label above the value (design
language §8: uppercase eyebrows are for overlines, not for ten stacked form labels). The focus ring
is always drawn and merely transparent when unfocused, so focusing costs no layout shift. Keeps the
`String` API deliberately, so migrating the editor was purely visual.

**`YattaActionSheet` header slots** — `leading` (the object's art; the caller sizes it, since only it
knows cover vs page thumb) and `supporting` (`ColumnScope`, the quiet detail). Two slots rather than
one opaque `header`, so the sheet keeps owning the identity layout instead of every caller rebuilding
it. Both default null, composing to exactly the previous title-only header.

**`SheetCover`** + **`ComicFilePath`** — a 40dp 2:3 cover for sheet headers, and a pure,
platform-agnostic reducer from a `content://` SAF URI to the folders that place the file
(`Books / Claymore [Digital] [VIZ Media]`). No `android.net.Uri`, so it unit-tests without
Robolectric; 8 tests including a literal `+` that `URLDecoder` would otherwise turn into a space.

**`MatchMode` + `rememberMatchMode`** (`ui/metadata/`) — the match flow's hoisted state. The flow is
two surfaces over **one** ViewModel (a search sheet, then a mode on the grid behind it), so neither
can own it: `SeriesDetailScreen` holds it and hands it to both.

**`MatchModeCoverCard`** — one volume as reviewed: matched volume as a `CoverBadge`, include/leave-out
in the TopEnd corner, `error` hairline when unmatched. Tap includes/excludes (the whole tile);
long-press remaps via the same `DropdownMenu`, re-anchored.

**`MatchModeBar`** — glass, floating over the covers it is about. Series-info-only toggle, "N of M
selected", unmatched count, Confirm.

**`CoverSelection` / `CoverSelectionBadge`** + `CoverCard`'s `selection` / `outlineColor`.

## Design decisions

- **The covers are the review.** The old review screen described 27 covers in words on a screen you
  reached by leaving those covers behind. Match mode puts the state on the art. This is design
  language §1 ("the art is the interface") applied to a utility flow, and it is why the 20dp
  `Checkbox` could go: skip is the tile's selected state, which is the language `CoverCard` already
  speaks.
- **Glass vs container, both halves of one rule.** `MatchModeBar` is glass because it floats over live
  art. The search sheet is container because it is modal over a scrim. The plan originally specified
  `FloatingGlassSearchField` *inside the sheet* — wrong, and it contradicted `YattaField`'s own KDoc
  from earlier in the same plan. (It would also have shipped the library's hardcoded
  "Search series…" placeholder and a "%d **series**" count chip over MangaDex results.)
- **Identity is not an action.** `CoverAction.Info` was an icon-and-label row with an empty `onClick`
  at the top of the list — data wearing an action's clothes. It moved to the header, where nothing
  implies it responds to a tap. `RemoveFromLibrary` — a permanently-disabled "(coming soon)" row — was
  deleted outright; a promise is not a feature.
- **Series-info-only is one batch toggle.** It is a per-batch decision in practice, and 27 identical
  checkboxes were 27 chances to write back an inconsistent plan. The edition case already set every
  entry at once, which was the existing evidence it was always batch-shaped. Per-entry storage in
  `MatchEntry` is unchanged; `Review.seriesOnly` **derives** the control's state back off the entries,
  so there is no second copy of the truth to drift.
- **Assisted injection over `SavedStateHandle`.** Both metadata ViewModels now take their id from the
  caller (polish-13's pattern), because neither flow is a destination any more.
- **The unmatched hairline is conditional.** It shows only when a volume is actually being written
  (`unmatched && included && !seriesOnly`) — with series-info-only on, every issue gets the same
  series fields whether or not it matched, so a hairline on every tile would be crying wolf.

## What was cut, and why

- **The exceptions sheet.** With no confidence score, "exceptions" = "unmatched", so the sheet would
  be rows-with-remap-dropdowns: **a smaller copy of the very screen this plan deletes**, plus a second
  implementation of an interaction the tile already has, gated on an invented ~⅓ threshold. The grid's
  hairlines are the review. If scanning a long series proves annoying, the non-duplicating answer is
  "jump to next unmatched" in the bar.
- **`PageActionsSheet`'s thumbnail.** It has no thumbnail source — only `getPageFile`, a suspend that
  extracts a **full-resolution** page. A 40dp header driven off that would decode a whole page per
  sheet open: precisely the OOM-shaped mistake [[page-thumbnails-design]] exists to prevent. Its
  `Info` row has the same fake-row defect and should move to `supporting` in the same change.

## Corrections made to the plan while implementing

Recorded because each was reasoning the plan asked a future reader to trust:

1. **"An in-progress match won't survive process death."** False. `_uiState` is a plain
   `MutableStateFlow` that `init` resets to `Search`; `SavedStateHandle` only ever carried `seriesId`.
   A half-finished review has *always* been lost. Open question 2 was resolved, not accepted.
2. **"Use `FloatingGlassSearchField` in the sheet."** Breaks the glass/container rule — see above.
3. **"`SeriesDetailScreenContent` is near the 300-line cap."** It was 580, ~2×.
4. **"The score already exists."** `VolumeMatcher` is a deterministic exact map; `MatchEntry` carries
   no score. E's confidence work means *inventing* one.

## Known gaps

- **Never run on a device → #90 for the match surfaces.** No device or emulator was attached for
  tasks 6–10, so match mode, the search sheet and the split series-detail screen were unseen when
  this landed; task 6's "pixel identical" check was done by normalised code diff instead. Series
  detail has been seen since (2026-08-10, 34 volumes with read badges, screenshotted). The match
  surfaces have not, and they are enumerated in #90 along with the rest of the match flow.
- **~~`VolumeMatcher` matches 1 of 27~~ — resolved as *not a bug*.** The Claymore series' "missing"
  volumes are MangaDex's licensed-stripped aggregate: the remote data really does carry one matchable
  volume, so 26 hairlines was the matcher reporting the truth, and E's "24 of 27" framing was the
  wrong expectation. `VolumeMatcherTest`/`MetadataApplierTest` lock that honest behaviour in rather
  than leaving it to memory. The same investigation did surface a real, separate defect in name
  parsing — VIZ digital naming (`… - c001-004 (v01) …`) needs the *volume*, not the chapter range's
  start — fixed under [[chapter-aware-matching-plan]] and [[comic-name-parser-design]].
- **`CoverCard.kt` is over the 300-line cap** — now tracked with the rest of the line-cap drift in
  **#69**. ~140 lines are five `@Preview`s documenting every card face (the only way to see match
  mode without a device); splitting previews out would break the convention every other
  design-system file follows.
- **~~12 orphaned strings app-wide~~ — fixed 2026-08-20 (#70).** All were verified pre-existing at
  this plan's first commit and were removed with the rest of lint's `UnusedResources` list: 24
  strings and one plural, fossils of retired UI.
- **~~`LibrarySelectors.kt` does not exist~~ — closed.** It exists now
  (`ui/library/LibrarySelectors.kt`, with `LibrarySelectorsTest` beside it); the selectors no longer
  live inside `…ScreenContent.kt`, so `LibraryViewModel` no longer imports domain logic from a UI
  file.
- **Field locking — closed; E's confidence score — *no issue*, still deferred.** Field locking was
  the important one ("the editor and the fetcher write the same `ComicInfo.xml` with no arbitration,
  so a hand-edited Publisher is silently eaten by the next fetch") and it shipped on 2026-07-18 as
  per-field locks with reset-to-fetched ([[unified-modals-design]], Room `v3 → v4`). The confidence
  score stays deferred with its write-up in the plan — a display refinement nobody has asked for.
