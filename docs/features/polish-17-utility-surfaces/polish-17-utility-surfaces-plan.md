---
type: plan
feature: polish-17-utility-surfaces
status: complete
tags:
  - type/plan
  - status/complete
  - feature/polish-17-utility-surfaces
---

# Utility Surfaces — Plan

> Aligns the metadata retrieval flow, the metadata edit sheet, and the long-press modals with
> [[design-language-plan]]. Six directions were explored (A–F) with mockups and references:
> https://claude.ai/code/artifact/0eb33057-31cb-4af9-b161-13f371d3aa5e
>
> **This plan implements A → F → D+E.** Two findings from the same pass are deliberately *not* here
> and want their own plans — see *Deferred* at the bottom.

## Context

[[unified-controls-plan]] (shipped, `a5577cd`) pulled buttons, the dialog, and the sheet *containers*
into a shared set, and explicitly excluded fields, checkboxes, dropdowns, and layout. That exclusion
is the remainder this plan picks up: the app's three "utility" surfaces, built as forms and tables
while the rest of the app became a dark editorial gallery.

Three findings shape the whole approach.

### 1. The match screen paints its text black

`MetadataMatchScreenContent:45` is a bare `Column` — no `Surface`, no `Scaffold`. `YattaTheme`
(`ui/theme/Theme.kt`) is a `MaterialTheme` with no `Surface` of its own, and `MainActivity` wraps the
nav host in a plain `Box`. Nothing provides `LocalContentColor`, so it resolves to Compose's default
**`Color.Black`**, and every `Text` that inherits its color paints black on the near-black canvas.
The split is exact and matches the screenshots:

| Renders | Why |
|---|---|
| `"27 issues"` (`MetadataMatchReviewContent:99`) | hardcodes `color = onSurfaceVariant` |
| `"No match"` / `"Vol. 1"` (`:162`) | `OutlinedButton` provides its own content color |
| `"Write back"` (`:78`) | `YattaPrimaryButton` sets `contentColor` |

| Invisible | Why |
|---|---|
| Series title (`:92`), per-issue name (`:137`) | `titleLarge` / `bodyLarge`, no explicit color |
| `"Skip"` / `"Series info only"` (`:145`, `:153`) | `labelMedium`, no explicit color |
| Result title + summary (`MetadataSearchResultCard:78`, `:89`) | no explicit color |
| Screen title (`MetadataMatchScreenContent:78`) | no explicit color |

The sheets are unaffected: `ModalBottomSheet` derives `contentColor` from its container. That is why
the symptom only shows on nav destinations — and why it survived this long.

### 2. The review screen is a worse copy of a screen that already exists

`SeriesDetailScreenContent` **already** renders a series' comics as a cover grid with page-count
badges. `MetadataMatchReviewContent` renders the same comics as 27 checkbox rows with no art. The
review screen is series detail, minus the art, plus a nav hop. This is the largest
[[design-language-plan]] §1 violation in the app ("the art is the interface") — it fails the first
principle, not a token.

### 3. Info is data wearing an action's clothes

`CoverActionsSheet:37` renders Info as a `SheetAction` with `onClick = {}` — the first row of the
list, looking tappable, doing nothing. Its detail (`SeriesDetailScreenContent:513`) prints
`cwp.comic.fileUri` raw: `content://com.android.externalstorage.documents/tree/primary%3ABooks/…`,
ellipsized mid-string. And `RemoveFromLibrary:101` is a permanently-disabled "(coming soon)" row.

## Scope

**Included — A, F, D+E's structure:**

- **A** — the `Surface` fix; `YattaField` replacing eleven stock `TextField`s; the match search
  adopting `FloatingGlassSearchField`.
- **F** — `YattaActionSheet` gains a header slot; Info becomes header metadata rather than a fake
  action row; the decoded path replaces the raw URI; the dead `RemoveFromLibrary` row is deleted.
- **D** — the match flow stops being a nav destination. Search becomes a sheet over series detail;
  review becomes a **match mode** on the series-detail grid itself.
- **E's structure only** — the exceptions sheet and the "24 of 27" framing, driven by the *existing*
  binary matched/unmatched signal.

**Excluded:**

- **E's confidence score.** See *Deferred* — it does not exist yet and inventing it is domain work.
- **Field locking.** See *Deferred*.
- **Icon choice** — [[polish-16-phosphor-icons-plan]] owns every `imageVector`. This plan changes
  none; see *Sequencing*.
- `FloatingGlass.kt` — consumed, never restyled. The library, reader, and light theme.
- The MangaDex network layer, `VolumeMatcher`, `MetadataApplier`, write-back, and Room. **No schema
  change.**

## Approach

### A · The `Surface` fix — in the theme, not the screen

```kotlin
MaterialTheme(colorScheme = colorScheme, typography = YattaTypography) {
    Surface(color = MaterialTheme.colorScheme.background, content = content)
}
```

Per-screen `Surface`es would fix these two screens and leave the next forgetful screen to rediscover
the bug. In the theme, `LocalContentColor` is `onBackground` everywhere by construction.

> **Verified safe for the reader.** `ReaderScreenContent:79` and `:95` both draw
> `Modifier.fillMaxSize().background(Color.Black)` themselves, so OLED true-black survives a
> `#0B0C0F` root. (Noticed in passing: `ReaderBlack` in `Color.kt:25` is **dead** — the reader
> hardcodes `Color.Black`. Out of scope.)
>
> **D makes the current symptom moot** — it deletes the only rootless destination. Do this anyway:
> the bug is in the theme, not in the screen, and the next destination will hit it too.

### A · `YattaField`

The design language argues against grey slabs competing with **cover art** (§5's no-card rule), not
against fields looking like fields. So `YattaField` stays a filled container — it just stops being
Material's:

| Aspect | Stock `TextField` today | `YattaField` |
|---|---|---|
| Fill | `surfaceContainerHighest` `#24272F` | `surfaceVariant` `#1E2127` (§2 "inert fills") |
| Shape | 4dp top-only + underline indicator | `YattaShapes.card` (12dp), **no** indicator |
| Label | M3 floating label | `labelSmall` eyebrow above the value, `onCanvasTertiary` |
| Focus | accent underline | 1.5dp accent ring + accent eyebrow |

The M3 underline is the loudest "default Android" tell in the app. Built on `BasicTextField` with a
`decorator`, mirroring `FloatingGlassSearchField` — already the proof that this app's fields want to
be hand-rolled rather than themed.

> **Field state.** `FloatingGlassSearchField`'s docs record why it takes a `TextFieldState` and not a
> hoisted `String`: round-tripping through an async `StateFlow` desynchronises the IME buffer (cursor
> snaps to 0, fast typing reorders characters).
>
> **Corrected during task 2 — `YattaField` ships the `String` overload only.** An earlier draft of
> this plan called for both overloads, but nothing in this pass would consume a `TextFieldState`
> one: task 8 moves the search onto `FloatingGlassSearchField`, which already has its own, and the
> edit form deliberately stays `String` (see *Deferred*). Shipping a second public overload with zero
> callers is speculative API — it lands **with** the deferred form-state pass, which is the thing
> that needs it.

> **Label case.** This plan calls `YattaField`'s label an "eyebrow", which would imply the app's
> existing uppercase-tracked-accent treatment (`SeriesDetailScreenContent`'s "SERIES", the hero's
> "CONTINUE READING"). It shipped **sentence case**: design language §8 reserves sentence case for
> "all labels and headers" and makes uppercase eyebrows "the single exception, used only above the
> hero / sections that warrant an overline". A form field is a label, not an overline, and ten
> stacked uppercase labels would spend the eyebrow's emphasis on chrome. Position and scale separate
> label from value; case does not.

### F · Identity, then actions

`YattaActionSheet` grows an optional `header` slot: cover thumbnail, `ComicDisplayName` title, and
metadata (`CBZ · 182 pages`, decoded path). Three problems collapse into one fix:

- **The fake row** — Info stops being a `SheetAction` with an empty `onClick` and becomes what it is:
  the object's identity.
- **The URI** — `Uri.decode`'d and reduced to its last two segments (`Books / Claymore`). The raw
  value is not something a person reads.
- **The missing cover** — a sheet about a cover, with no cover on it, opening over a grid of 27
  similar covers.

`PageActionsSheet` passes the page thumbnail; `ManageLibrariesSheet` passes no header and is
unchanged. `CoverAction.Info` and `CoverAction.RemoveFromLibrary` leave the sealed type; the
`infoDetail` param leaves `CoverActionsSheet`.

### D+E · The match flow becomes a mode plus two sheets

**This finishes what [[polish-13-metadata-edit-sheet-design]] started.** That pass converted
`MetadataEditScreen` from a nav destination into an inline sheet, for exactly these reasons.
`MetadataMatchScreen` is the last metadata destination standing.

| Step | Today | After |
|---|---|---|
| Search | `MetadataMatchUiState.Search`, full screen | A sheet over series detail |
| Review | `MetadataMatchUiState.Review`, full screen, 27 checkbox rows | **Match mode** on the series-detail grid |
| Exceptions | — (all 27 reviewed equally) | A sheet listing only the unmatched |
| Write back | pops back to series detail | already there; existing progress banner takes over |

**The ViewModel mostly lives.** `MetadataMatchViewModel` currently reads
`savedStateHandle["seriesId"]` (`:103`) and is `@HiltViewModel` + `@Inject`. It converts to
`@HiltViewModel(assistedFactory = …)` + `@AssistedInject` on `seriesId`, scoped by
`rememberScopedViewModelStoreOwner(seriesId)` — **the exact conversion polish-13 already performed on
`MetadataEditViewModel`**, including that owner's documented requirement to delegate
`HasDefaultViewModelProviderFactory`. The `Search` / `Review` sealed states survive as sheet/mode
states rather than screen states. `writeBackStarted` stops meaning "pop the back stack" and starts
meaning "leave match mode".

**Match mode on the grid.** Each existing cover gains: the matched volume as a `CoverBadge`, a
`CoverCheckBadge` for included/skipped, an `error` hairline when unmatched. **The two per-row
`Checkbox`es disappear** — skip becomes the tile's selected state, which is the language `CoverCard`
already speaks in the library. Remap stays the same `DropdownMenu`, re-anchored to a tile long-press;
[[unified-controls-plan]] correctly refused to restyle that `OutlinedButton` because *"it is a
`DropdownMenu` anchor, not a CTA"* — this plan doesn't restyle it, it re-anchors it.

**"Series info only"** moves from a per-row checkbox to one header toggle. It is a per-batch decision
in practice, and 27 identical checkboxes are 27 chances to produce an inconsistent write-back. The
edition case already sets it for every entry at once (`MetadataMatchViewModel:193–208`), which is the
existing evidence that it is batch-shaped. Per-entry storage in `MatchEntry` is unchanged — only the
control is hoisted.

> **`SeriesDetailScreenContent` is 580 lines** — already nearly double CLAUDE.md's 300-line cap,
> before adding a mode. **Splitting it is part of this work, not a follow-up.** Proposed split:
> `SeriesDetailHeader.kt` (hero + backdrop), `SeriesDetailGrid.kt` (the cover grid + its sheets),
> `SeriesDetailScreenContent.kt` (composition + state). Match mode then lands as a real hoisted state
> on the grid, not a flag sprinkled through a 580-line file. Do the split **before** the mode
> (task 6), so the mode is added to a file that can accept it.

### Sequencing against `polish-16-phosphor-icons`

~~**Land this plan first**~~ — **overtaken by events.** This plan argued for going first because it
deletes icon call sites (the `RemoveFromLibrary` row, the search `leadingIcon`, the whole match
screen), so migrating them to Phosphor beforehand would mean doing that work twice. Phosphor landed
anyway during task 4: `YattaIcons` now exists and every sheet names its icons through it.

The cost was as predicted but small: task 5 deletes a `YattaIcons.Delete` reference that was just
migrated, and tasks 8–9 will delete a few more. Nothing is blocked. Icon call sites this plan removes
should simply be dropped from any remaining Phosphor accounting rather than re-migrated.

## Tasks

Build (`assembleDebug`) after each task, per CLAUDE.md. Tasks 1–3 and 4–5 and 6–9 are independently
shippable groups.

**A — material**

1. **The `Surface` fix.** `YattaTheme` wraps `content` in `Surface(color = colorScheme.background)`.
   Verify on device: match screen titles appear; reader still `#000000`; library unchanged. Ship
   alone — independently valuable and revertible.
2. **`YattaField`** in `ui/designsystem/YattaField.kt` — `String` overload (see the corrections
   above), `surfaceVariant` / `YattaShapes.card` / sentence-case label / accent focus ring, +
   `@Preview` (filled, empty+placeholder, focused, multi-line, disabled). ✅ *Done. Builds and lints
   clean, but has no caller until task 3, so it is not yet observable on device — task 3 is what
   proves it.*
3. **Migrate the edit form.** `MetadataFieldSections`' `MetadataTextField` → `YattaField` (`String`
   overload). All ten fields. No layout change. ✅ *Done. Every field routes through the one private
   `MetadataTextField` wrapper, so this was a single swap. Verified on device: fill measures
   `(31,33,38)` against `surfaceVariant` `(30,33,39)` — the 1-per-channel delta is this panel's
   colour transform, which shifts the accent to `(237,116,69)` too; no indicator underline; all
   eight single-width fields are a uniform 93px (~53dp) whether empty or filled; the focus ring is a
   3px (~1.7dp) accent edge present only on the focused field, and both focused and unfocused fills
   start at exactly x=392, so it costs no layout shift.*

**F — sheets**

4. **`YattaActionSheet` header slot.** ✅ *Done. Shipped as two slots rather than one opaque `header`:
   `leading` (the object's art — the caller sizes it, since only it knows cover vs page thumb) and
   `supporting` (`ColumnScope`, the quiet detail under the title). One raw `header` slot would have
   let each caller rebuild the identity layout by hand — the very duplication `YattaActionSheet`
   exists to kill — whereas these two let the sheet keep owning the row. Both default to null.
   Verified on device: with both null, every element of `CoverActionsSheet` sits at **byte-identical
   uiautomator bounds** before and after, so the `Text` → `Row { Column { Text } }` refactor is a
   true no-op for the other two callers.*
5. **`CoverActionsSheet` adopts it.** ✅ *Done, except the page thumbnail — see below. `infoDetail` →
   `cover` + `detail`; `CoverAction.Info` and `CoverAction.RemoveFromLibrary` deleted from the sealed
   type, both factories, `CoverActionsTest`, and `strings.xml`; new shared `SheetCover` (40dp, 2:3)
   used by both call sites; new pure `ComicFilePath.folderLabel` + 8 unit tests replaces the raw URI.
   Verified on device: the volume sheet reads cover / **"Claymore - c001-004 (v01) [Digital] [VIZ
   Media]"** / **"CBZ · 182 pages"** / **"Books / Claymore [Digital] [VIZ Media]"**, then four rows
   that all do something; the series sheet reads cover / "Claymore" / "27 vols · Unread". No
   `content://` and no "(coming soon)" anywhere in either dump.*

   **`PageActionsSheet`'s thumbnail is deferred, deliberately.** It has no thumbnail source — only
   `getPageFile`, a suspend that extracts a **full-resolution** page to a temp file for sharing.
   Driving a 40dp header off that would decode a whole page on every sheet open, which is precisely
   the OOM-shaped mistake [[page-thumbnails-design]] existed to fix. Doing it properly means handing
   the sheet a `PageThumbnailStore` key, which is plumbing this pass does not need. Its `Info` row has
   the same fake-row defect and should move to `supporting` in the same change.

**D+E — the flow**

6. **Split `SeriesDetailScreenContent`** (580 → three files under the cap). Pure refactor, no
   behavior change. Build + verify the screen is untouched visually. ✅ *Done. 585 → `SeriesDetailScreenContent.kt`
   194 (selectors, the `Box` scaffold, the two `FloatingGlassCircle`s, `toComicInput`, previews),
   `SeriesDetailHeader.kt` 280 (`SeriesHeader` + `SeriesHeaderText` + `SeriesBottomStrip`),
   `SeriesDetailGrid.kt` 186 (the `Loaded` branch: grid, actions sheet, `ComicInfoDetail`).
   `SeriesHeader` went `private` → `internal`, since Kotlin's `private` is file-scoped; `SeriesBottomStrip`
   and `ComicInfoDetail` stay `private` beside their only caller. `SeriesHeaderText` is a new extraction
   — the header's text column was inline and would have carried `SeriesDetailHeader.kt` past the cap.*

   **No device was attached, so the visual check was done mechanically instead:** diffing the old
   file's code against the union of the three new ones (imports stripped, whitespace normalised,
   sorted) leaves only reflows, FQN→import cleanups (`androidx.compose.ui.graphics.Color` → `Color`
   in a file that already imported it), the `uiState` → `state` rename inside the grid, the new
   signatures, and KDoc. No behavior-bearing line is unaccounted for. The two hazards of extracting a
   composable were checked by hand: `Modifier.weight(1f)` still resolves at the call site inside
   `RowScope` with its chain order intact, and `actionsSheetComic`'s `remember` keeps the same
   composition lifetime (it lives exactly as long as the `Loaded` branch either way). **Still worth a
   glance on a real device** when one is next available.
7. **`MetadataMatchViewModel` → assisted injection.** `savedStateHandle["seriesId"]` →
   `@AssistedInject` on `seriesId`, per `MetadataEditViewModel`'s pattern. `writeBackStarted` renamed
   to reflect "exit match mode". Update existing VM tests. ✅ *Done. `@HiltViewModel(assistedFactory =
   Factory::class)` + `@AssistedInject` + a nested `Factory`, exactly mirroring `MetadataEditViewModel`.
   `writeBackStarted` → **`matchCommitted`** — the literal "exit match mode" reads as an imperative
   rather than a signal (`viewModel.exitMatchMode.collect {}`), so it is named for what happened; the
   caller decides that means leave. `MetadataMatchScreen` takes `seriesId` and calls the factory via
   `creationCallback`; the nav host reads the arg and passes it. Both are deleted in task 8 — kept
   working here so this commit stands on its own. All 9 VM tests pass (the `SavedStateHandle` fixture
   is gone; construction is now `MetadataMatchViewModel(seriesId = 10L, …)`).*
8. **Search as a sheet.** ~~New `MetadataMatchSheet` … hosting the `Search` state with
   `FloatingGlassSearchField` + `MetadataSearchResultCard`.~~ ✅ *Done, but **not with
   `FloatingGlassSearchField`** — that instruction was wrong twice over:*

   - *It breaks [[unified-controls-plan]]'s codified "one rule, two materials": **glass is chrome over
     live art; container is modal-over-a-scrim**. A sheet is the second. `YattaField`'s own KDoc —
     written in task 2 of this plan — already says "a field inside a sheet or a form is container".
     The plan's task 8 contradicted the plan's task 2.*
   - *`FloatingGlassSearchField` is not a generic pill. It hardcodes `R.string.library_search_placeholder`
     ("Series series…") and a `library_search_match_count` chip that reads "%d **series**" — it would
     have labelled MangaDex results as library series.*

   *So the sheet uses **`YattaField`**, which also makes the search field and the ten edit fields one
   family — the actual goal of the pass. `YattaField` gained a `keyboardActions` param (it already took
   `keyboardOptions`; the submit action is its pair) to keep the existing IME-Search behavior.*

   *Also shipped: `MetadataMatchSheet` (VM wiring, mirrors `MetadataEditSheet` exactly) +
   `MetadataMatchSheetContent` (211 lines). `MetadataMatchScreen`, `MetadataMatchScreenContent`, the
   `METADATA_MATCH` route, `Routes.metadataMatch()`, and the nav destination are all deleted —
   **`SeriesDetailScreen` now takes `seriesId`** and owns both sheets. The header's one back button
   that meant both "step back to search" and "leave the flow" is now two: back (review only) and ×.
   Dead strings `metadata_match_search_action` / `metadata_match_searching` deleted (both were already
   orphaned at HEAD); `metadata_match_search_placeholder` → `metadata_match_search_label`. `Theme.kt`'s
   task-1 comment no longer names the deleted class.*

   > **`Review` is temporarily hosted inside the sheet** (`MetadataMatchReviewContent` under a
   > `weight(1f)`), because task 8 deletes the only thing that rendered it and task 9 is what gives it
   > a real home. It works; it is not the destination. Task 9 deletes that branch.
   >
   > **Still orphaned:** `metadata_match_entry_chapters` (already dead at HEAD). Left for task 9/10 —
   > it belongs to the review block that task 9 rewrites.
9. **Match mode.** ✅ *Done. The grid is the review: each cover carries its matched volume as a
   `CoverBadge`, include/leave-out in the TopEnd corner polish-11 emptied, and an `error` hairline
   when it found no volume. Tap includes or leaves out (the whole tile, not a 20 dp `Checkbox`);
   long-press remaps via the same `DropdownMenu`, re-anchored. `MetadataMatchReviewContent` and
   `MatchReviewEntryRow` deleted; `ToggleSeriesOnly(comicId)` → `SetSeriesOnlyForAll(Boolean)`, per
   the user's call on open question 1.*

   *New: `MatchMode` + `rememberMatchMode` (the flow is two surfaces over one ViewModel, so neither
   can own it — `SeriesDetailScreen` hoists it and hands it to both; the VM is created only while the
   flow is open, since its `init` fires a network search), `MatchModeBar` (glass — it floats over the
   covers, which is exactly what the rule is for), `MatchModeCoverCard`, `CoverSelection` +
   `CoverSelectionBadge`, and `CoverCard`'s `selection` / `selectionDescription` / `outlineColor`.
   `MetadataMatchState.kt` extracted from the ViewModel (327 → 243 lines): four files now speak those
   types and only the VM cares how they are made. Two new VM tests (11 total, all passing) — note
   `ToggleSeriesOnly` **never had one**, so deleting it broke nothing, which is its own finding.*

   **Two deviations from this task as written:**

   - *The **exceptions sheet is not built.** With no confidence score, "exceptions" = "unmatched", and
     an exceptions sheet is a list of rows with remap dropdowns — i.e. **a smaller copy of the review
     screen this plan exists to delete** (§2). It would also be a second implementation of remap,
     gated on the invented ~⅓ threshold of open question 3. The grid already marks unmatched tiles
     loudly and remap already lives on the tile. If finding them in a long series proves annoying, the
     non-duplicating answer is "jump to next unmatched" in the bar, not a second surface.*
   - *"Series info only" is in **the bar, not the hero header**. The bar is match mode's own chrome and
     already holds Confirm; the hero header is about the series, and would have put a control for a
     transient mode inside permanent furniture.*

   > **`CoverCard.kt` is 348 lines**, over CLAUDE.md's cap. Left deliberately: ~140 of it is five
   > `@Preview`s documenting every card face (including the new selection states, which are the only
   > way to see match mode without a device). Splitting previews into their own file would break the
   > convention every other design-system file follows, and `FloatingGlass.kt` (344) already sits here.
   > See task 10's note on the cap.
10. **Sweep.** `ktlintFormat` / `ktlintCheck`; grep `ui/metadata/` for leftover raw `TextField(` /
    `Checkbox(`; confirm no orphaned strings; confirm every file is under 300 lines.

    ✅ *Done. `ktlintCheck` + `assembleDebug` clean; **303 tests across 38 classes, 0 failures**
    (`--rerun-tasks`, not an up-to-date no-op). No raw `TextField(`/`Checkbox(` in `ui/metadata/`. No
    dangling reference to anything deleted — the only greps that hit are KDoc prose deliberately
    naming what each thing replaced. Every public symbol this plan added has a caller (no dead API).*

    ***Strings: this plan orphaned zero.*** *Every string it stranded, it deleted in the same commit.
    A full audit found 12 orphans app-wide — `home_open_prompt` / `home_open_file` / `home_open_folder`,
    `reader_loading`, `convert_to_cbz_converting` / `_done`, `reader_page_actions_cover_updating`,
    `library_search_close_desc`, `series_volume_format`, `series_issue_unknown`,
    `comic_untitled_fallback`, `cover_actions_open_desc` — **all 12 verified pre-existing at `f2ac8a4`**
    (the plan's own first commit). Left alone: deleting them is a drive-by, and `home_open_*` may be a
    parked entry point rather than dead. Recorded here as a real finding for whoever wants it.*

    ***The "every file under 300 lines" check was wrong as written*** *and is restated: it was never
    true of this repo — 12 files predate this plan over the cap (`HeroCarousel` 607,
    `LibraryScreenContent` 467, `LibraryScanWorker` 429, `ReaderViewModel` 421, …), and test files
    routinely exceed it (`ReaderViewModelTest` 768). Of the 29 `.kt` files this plan's commits touched,
    three are over: `CoverCard.kt` 348 (deliberate — see task 9), `LibraryScreenContent.kt` 467
    (pre-existing; task 5 only swapped two arguments in it — see Deferred #4), and
    `MetadataMatchViewModelTest.kt` 383 (a test, already 327 before this plan; splitting one VM's tests
    across files to satisfy a cap aimed at production comprehension would be worse than the cap).*

## Open questions

1. ~~**Batch "Series info only" (task 9).**~~ **Resolved 2026-07-17: batch, one toggle.** Shipped in
   task 9 as `SetSeriesOnlyForAll(Boolean)` in the match bar. Per-entry storage in `MatchEntry` is
   unchanged — `MetadataMatchUiState.Review.seriesOnly` derives the control's state back off the
   entries, so there is no second copy of the truth to drift.
2. **Does match mode survive process death?** ~~As a mode, an in-progress match is lost on process
   death — a real regression from "destination" semantics.~~ **Corrected during task 7: there is no
   regression to accept, because there was never anything to lose.** `MetadataMatchViewModel._uiState`
   is a plain `MutableStateFlow` that `init` resets to `Search`; `SavedStateHandle` carried only
   `seriesId`, never the review. A half-finished match has always died on process death. The mode
   changes only *where the user lands afterwards* — the search step today, plain series detail once
   it is a sheet — which is arguably the better of the two. **Resolved, not blocking.**
3. ~~**Exceptions sheet vs. inline.**~~ **Resolved by not building it (task 9).** With no confidence
   score, "exceptions" = "unmatched", so the sheet would be rows-with-remap-dropdowns — a smaller copy
   of the review screen this plan deletes, and a second implementation of an interaction the tile
   already has, gated on an invented threshold. The grid's hairlines are the review. If scanning a
   long series for them proves annoying, the non-duplicating fix is "jump to next unmatched" in the
   bar.
4. **`clampSeed`.** §2 mandates ≥4.5:1 for seed-backed fills; never implemented, deferred by
   [[unified-controls-plan]]. Not needed by this plan — no new seeded fill ships here. Left alone
   deliberately; it belongs with whatever next seeds a surface.

## Deferred — two plans this pass produced but does not implement

1. **Field locking** (`polish-18`?). Komga and Kavita both converged on per-field locks: edit a field,
   it auto-locks, and a refresh won't overwrite it.

   > **The data-loss half of this is now fixed** (2026-07-17, follow-up to this plan — see the
   > VolumeMatcher/writer investigation below the tasks). Both writers were *replacing* `ComicInfo.xml`
   > rather than merging, so every fetch **and** every manual save deleted fields it never modelled
   > (`Title`, `Publisher`, `AgeRating`, `LanguageISO`, plus `Number`/`Volume` on unmatched comics).
   > `MetadataApplier` and `MetadataEditViewModel` now overlay onto the existing file. That was the
   > *unconditional* destruction; the fetcher no longer clobbers anything the user didn't ask it to.

   What remains for real field locking is the narrower, opt-in case: the user hand-edits a field the
   fetcher *does* own (Summary, Writer, Genre), and wants a later fetch to leave that specific field
   alone. The merge can't decide that on its own — both sides have a value, and "keep mine" is a user
   intent, not a null check. That still wants a Room migration (`v2→v3`) and a lock affordance per
   `YattaField`. Kavita's own bug tracker is a good argument for locks living in the schema, not sheet
   state. Refs: https://komga.org/docs/guides/edit-metadata/ · https://github.com/Kareadita/Kavita/issues/4228
2. **Confidence + diff** (E proper). Show a match score, auto-accept above a threshold, and render the
   fetch path as a `was → now` diff rather than a blank form. **The score does not exist today** —
   `VolumeMatcher` is a deterministic exact map and `MatchEntry` carries no score, so this means
   inventing one (a normalised title distance on the search side) and defending a threshold. Domain
   work, and the only part of this exploration that can be *wrong* rather than merely ugly. beets is
   the reference: it shows a similarity %, prints only what changed, and above ~98% doesn't ask at
   all. Ref: https://beets.readthedocs.io/en/stable/guides/tagger.html
3. **Edit-form field state.** Task 3 keeps the `String` overload, so the form retains today's latent
   IME desync under fast typing. Moving it to `TextFieldState` reshapes `MetadataEditViewModel`'s
   event surface and deserves its own pass.
4. **`LibrarySelectors.kt` does not exist.** Noticed during task 6: `LibrarySelectorsTest` tests four
   pure selectors — `selectHeroContent` / `selectRecentlyAddedSeries` (in `LibraryScreenContent.kt`)
   and `selectReadTarget` / `selectFeaturedComic` (in `SeriesDetailScreenContent.kt`) — so the test is
   named after a production file nobody ever wrote. It also means `LibraryViewModel` imports
   `selectReadTarget` *from a `…ScreenContent.kt` file*, which is a ViewModel reaching into a UI file
   for domain logic. Consolidating all four is the fix; task 6 moved none of them, because moving only
   the two it owns would make the test half-true and leave the smell in place. Cheap, and it wants
   `LibraryScreenContent.kt` (467 lines, also over the cap) in the same pass.

## Verification

- `assembleDebug` after each task; `ktlintCheck` clean.
- `test` passes. Tasks 7 and 9 touch `MetadataMatchViewModel` — update its tests for assisted
  injection and `SetSeriesOnlyForAll`. Tasks 1–6, 8, 10 touch no tested logic (verified: no existing
  test references these composables).
- **Task 1 regression check** — the point of a theme-level `Surface`:
  - Reader still pure `#000000` (pixel-check a screenshot, do not eyeball — see
    [[feedback-ondevice-tap-coords]]).
  - Library / series detail / hero unchanged.
  - Match screen shows its titles, on `#0B0C0F`.
- **Task 6 regression check** — the split is a pure refactor: series detail must be pixel-identical
  before and after. *No device was attached, so this was verified by normalised code diff instead —
  see task 6. A device pass is still owed.*
- **On-device manual** (tablet): ~~search sheet is the same pill as library search~~ — **corrected in
  task 8:** the sheet's field is a `YattaField`, deliberately *not* the library's glass pill (glass is
  chrome over art; a sheet is container). Check instead that it is the same field as the edit sheet's;
  the ten edit fields
  have no M3 underline; match mode badges land on the covers already on screen; no nav hop occurs
  during the whole flow; the actions sheet shows a cover and a readable path.
- Grep: no raw `TextField(` in `ui/metadata/`; no `MetadataMatchScreen` route; no
  `cover_actions_remove_from_library` / `metadata_match_entry_skip` / `_series_only` strings; every
  touched file < 300 lines.

> **Note on prior passes:** [[polish-12-multiple-library-roots-design]] and
> [[polish-13-metadata-edit-sheet-design]] both still carry outstanding on-device verification (no
> emulator in those sessions). This plan edits the same sheet as polish-13 — worth clearing all three
> in one device pass.

## Follow-up: the "1 of 27" report was a metadata-bulldozer bug in disguise (2026-07-17)

A user report — "only 1 of 27 Claymore volumes match" — was assumed to be a `VolumeMatcher` bug.
Investigated from evidence rather than by reading, and it decomposed into one non-bug and one real,
worse bug.

**Not a bug: `VolumeMatcher` and `FilenameParser`.** Probed with the real filenames and the live API:
- `FilenameParser` turns all 27 `Claymore - c001-004 (v01) …` filenames into `1.0`–`27.0`. Correct;
  its KDoc even cited that filename, but nothing had tested it. Now locked in (`FilenameParserTest`).
- `VolumeMatcher` matches 27/27 against a complete aggregate. Correct. Now locked in
  (`VolumeMatcherTest`).
- `GET /manga/be8fe64b-…/aggregate` returns **three** volume buckets: `"27"`, `"26"`, `"1"`. The
  English feed reports **6 chapters total**. Claymore is licensed by VIZ; MangaDex removes licensed
  chapters but keeps the series page. So search finds it, everything looks right, and the volumes
  simply aren't there. The matcher reporting 3-of-27 is the truth, not a defect. (The original report
  said "1"; the real number is 3 — either way, the provider, not Yatta.)

**The real bug this surfaced: write-back replaced `ComicInfo.xml` instead of merging it.** Both write
paths — `MetadataApplier` (fetch) and `MetadataEditViewModel.save` (manual editor) — built a fresh
`ComicMetadata`, and `ComicInfoWriter` omits null fields while `CbzMetadataWriter` rewrites the archive
entry wholesale. So **every** write silently deleted every field the builder left null: `Title`,
`Publisher`, `AgeRating`, `LanguageISO` unconditionally, plus `Number`/`Volume` on any unmatched comic
(24 of 27 for Claymore). Room survived (its DAO coalesces); the file did not. This made the *correct*
action for Claymore — "series info only" — actively destructive.

**Fix:** both writers now overlay onto the existing file. The rule is *a fetched/edited value wins;
otherwise keep what the file had*. Fields the fetcher isn't a source for, and fields the edit form
doesn't model, pass through untouched. Commits after `4a19a1b`; regression tests in
`MetadataApplierTest` and `MetadataEditViewModelTest`. This closes the *unconditional* data loss noted
under Deferred #1; opt-in field locking (keeping your value for a field the fetcher also owns) is still
its own pass.
