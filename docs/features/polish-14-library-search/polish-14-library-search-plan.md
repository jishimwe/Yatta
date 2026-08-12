---
type: plan
feature: polish-14-library-search
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/polish-14-library-search
  - polish-backlog
---

> **Implementation note (2026-07-16):** L1–L5 built and green (`assembleDebug`, `ktlintCheck`,
> `test`). Shipped the **`AnimatedContent` cross-fade** floor (also the reduced-motion path) rather
> than the `sharedBounds` stretch — it retires the `DockedSearchBar`, folds the whole cluster onto
> `FloatingGlass`, and adds the clear (×) + live count. The pill-grows-into-field `sharedBounds`
> morph is deferred as an optional enhancement (see Approach). On-device visual pass still pending —
> no tablet attached in the implementing session.
>
> **Fix (2026-07-16):** first on-device typing test surfaced character scrambling ("dude" → "duud"
> fast, "uded" slow) — the classic string-overload `BasicTextField` desync: the value was hoisted
> through the VM's `searchQuery` `StateFlow`, whose `combine` only re-emits *after* Room's
> `searchAllSeries(q)` returns, so the field's value lagged keystrokes by frames and the selection
> collapsed to 0. Fixed by migrating `FloatingGlassSearchField` to the **`TextFieldState`** overload
> (`BasicTextField(state = …)`): the edit buffer is owned locally and applies synchronously, and the
> query is pushed one-way to the VM via `snapshotFlow { state.text }` for filtering (`matchCount`
> stays async — a frame-late chip is invisible). Verified on device: slow per-character typing now
> holds exactly `dude`, count chip renders. Build/lint/test green.
>
> **✅ Shipped 2026-07-18:** full manual verification pass completed on device — morph, live filter
> + count chip, clear, `ImeAction.Search`, back-closes-search, Empty-state search, and the flat-glass
> material match all confirmed. See [[polish-14-library-search-design]] for the as-built writeup.

# Library Search — Glass Morph — Plan

> Ad hoc (2026-07-15): a design-review pass proposed three treatments for the library search bar —
> **A · Glass Morph** (the trigger becomes a glass pill that morphs into a full-width field),
> **B · Command Sheet** (a focused overlay with live series results + recents), and **C · Standing
> Bar** (a persistent bar with filter chips). **Option A was selected**: the lowest-risk fix that
> retires the stock Material bar, folds search into the app's `FloatingGlass` language, and adds the
> two missing affordances — a clear (×) button and a live match count — while being built as a glass
> *container* so B's result rows can drop in later without a rewrite.

## Context

Search today is the one library surface still wearing stock Material chrome. In
`LibraryScreenContent.TopOverlay`:

- The **trigger** is an ad-hoc `Surface(CircleShape, surface.copy(alpha = 0.72f), shadowElevation = 2.dp)`
  circle sitting in the top-end cluster next to two more identical circles (manage-libraries, rescan)
  and the accent Add `FloatingActionButton`. None of these use the `FloatingGlass` primitives that the
  reader chrome and every back-button screen already share — the Library cluster is the last holdout
  (flagged as still-open in the floating-glass-chrome notes).
- Tapping it flips `searchActive` and swaps the whole overlay for Material 3's **`DockedSearchBar`** —
  an opaque grey field with default shape/elevation that shares no material, shape, or motion with the
  rest of the app. The swap is a hard cut (cluster vanishes, bar appears).
- There is **no clear (×)** affordance and **no sense of how many series matched** (the grid below just
  re-filters).

Search itself is already fully wired end-to-end and needs no change: `LibraryViewModel.searchQuery`
(a `MutableStateFlow`) → `flatMapLatest` → `LibraryRepository.searchAllSeries(q)` → filtered
`uiState.series`, with `onSearchQueryChanged` the only entry point. This plan is a **UI-only**
re-skin + interaction change over that unchanged data path.

## Scope

**Included:**
- New reusable **`FloatingGlassSearchField`** in `ui/designsystem/FloatingGlass.kt` — a full-width,
  44 dp glass field built on the existing `floatingGlassSurface()` helper: leading search icon, an
  in-house `BasicTextField`, an accent match-count chip (shown only while the query is non-blank), and
  a trailing clear (×) button. Deliberately a *container* (icon + input + trailing slot) so B's result
  list is an additive change later, not a rewrite.
- **Retire `DockedSearchBar`.** The active state renders `FloatingGlassSearchField`.
- **Migrate the resting cluster onto `FloatingGlass`:** the search trigger becomes a labelled
  `FloatingGlassPill` (search glyph + "Search") — the pill that grows; manage-libraries and rescan
  become `FloatingGlassCircle`s. The Add action **stays** the accent `FloatingActionButton` (accent is
  the one primary action; glass is for neutral chrome). This closes the "Library pinned cluster still
  on FloatingGlass" open item as a by-product.
- **The morph:** a shared-bounds transition between the resting pill and the active field so the pill
  physically stretches open (see Approach), with a reduced-motion crossfade/instant fallback.
- **Clear + count:** clear (×) empties the query and keeps focus; the count reads `uiState.series.size`
  while the query is non-blank.
- **Focus / IME / back:** request focus + show the keyboard on open, hide it on `ImeAction.Search`,
  clear focus on close; `BackHandler` closes search first.
- Extract the top-bar orchestration out of the already-oversized `LibraryScreenContent.kt` (597 lines)
  into a new `ui/library/LibraryTopBar.kt`.
- A backlog entry in `docs/comic-reader-android-plan.md` §12.

**Excluded:**
- **B (Command Sheet)** and **C (Standing Bar)** — result rows, recent-search chips, filter chips,
  and any always-visible/persistent bar. Kept as documented future directions; the field is built so B
  is additive.
- Any change to `LibraryViewModel`, `LibraryRepository`, DAOs, Room, or the search query/normalisation
  logic. No schema change, no migration.
- The two unrelated design-system backlog items ("Button uniformization", "Clarity pass") — this pass
  touches only the search/cluster chrome, no drive-by consolidation.
- Search on any surface other than the library (metadata match's own `TextField` is untouched).

## Approach

### The new field (`FloatingGlassSearchField`)

Add to `FloatingGlass.kt` alongside `FloatingGlassCircle`/`FloatingGlassPill`, reusing the private
`Modifier.floatingGlassSurface(hazeState, shape)` so material/border/shadow are pixel-identical to the
rest of the chrome. Signature roughly:

```
@Composable
fun FloatingGlassSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSearch: () -> Unit,
    focusRequester: FocusRequester,
    matchCount: Int?,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = null,
)
```

- 44 dp tall, `RoundedCornerShape(999.dp)` (same pill geometry as `FloatingGlassPill`).
- **`hazeState = null` on the library** → `floatingGlassSurface` falls back to the flat `GlassFlatColor`
  fill (`#16171B` @ .72), which is exactly the mocked look; no Haze source needs wiring on this screen.
- Leading `Icons.Default.Search`, tinted `MaterialTheme.colorScheme.primary` (accent) when the field
  holds focus, `GlassContentColor` otherwise.
- **`BasicTextField`** (not Material `TextField`) so the glass fill isn't fought by a Material
  container: `singleLine = true`, `textStyle = typography.labelLarge`/`bodyMedium` in `GlassContentColor`,
  `cursorBrush = SolidColor(colorScheme.primary)`, `KeyboardOptions(imeAction = ImeAction.Search)`,
  `KeyboardActions(onSearch = { onSearch() })`, `decorationBox` supplying the placeholder
  (`library_search_placeholder`) when empty.
- Trailing, right-aligned: the accent count chip (`matchCount` in a `primary`-tinted pill, `tabular-nums`,
  `contentDescription` from the `library_search_match_count` plural) shown only when
  `query.isNotBlank() && matchCount != null`, then a ~24 dp clear (×) button (`onClear`,
  `library_search_clear_desc`).

### The morph — reuse the root scope, drive it with a local `AnimatedContent`

The app already wraps the whole nav graph in one `SharedTransitionLayout` (`YattaNavHost`), exposing
`LocalSharedTransitionScope`; the Library route provides `LocalAnimatedVisibilityScope`. **That
route-level visibility scope can't drive this morph** — it stays "visible" the entire time you're on
Library and never toggles on `searchActive`, so there's no enter/exit for a shared element to animate
against. The correct shape:

1. Read `val sts = LocalSharedTransitionScope.current` (non-null on Library; guard with a plain-swap
   fallback if ever null).
2. Inside `LibraryTopBar`, a **local** `AnimatedContent(targetState = searchActive, transitionSpec = { fadeIn/fadeOut using Motion.effects })` whose per-state `AnimatedContentScope` *is* the
   `AnimatedVisibilityScope` the morph needs.
3. In both branches, tag the glass element with
   `Modifier.sharedBounds(sts.rememberSharedContentState("library-search"), this@AnimatedContent, …)`
   so the small right-aligned pill grows/moves into the full-width field. The `AnimatedContent`
   container is full-width; the resting cluster right-aligns inside it, the active field fills it.
4. Give the **leading search icon its own** `sharedElement` key so it glides across the two states
   instead of double-fading; let the "Search" label and the text field crossfade. Otherwise the
   matched glyph fades out and in on top of itself, which reads as a flicker mid-morph.
5. **Reduced motion** (`LocalReducedMotion`): skip `sharedBounds`, let `AnimatedContent` do a plain
   fade (or snap) — this doubles as the required reduced-motion path. Distinct shared-content keys mean
   no collision with the cover→reader transition already using this scope.

**Sequence it so the morph can never block the ship.** Build L3 as the `AnimatedContent` crossfade
first (no shared element) and confirm the whole flow — open, focus, type, count, clear, back, close —
works end to end; that alone already retires the stock bar and fixes the material. *Then* layer
`sharedBounds` on top as the stretch. If it fights the reused root overlay (z-order, bounds matching),
we ship the crossfade — which is also exactly the reduced-motion path, so it's needed regardless.

### Top-bar extraction

`LibraryScreenContent.kt` is already 597 lines (over the 300-line guideline). Move `TopOverlay` — and
the new resting-cluster + morph + focus/back plumbing — into a new **`ui/library/LibraryTopBar.kt`**.
`LibraryScreenContent` keeps owning `searchActive` (`rememberSaveable`, as today, so its
`onSearchClose` still clears the query) and passes `searchActive`, `query`, the callbacks, and the new
`matchCount` down; `LibraryTopBar` stays state-light. Drop the `DockedSearchBar` import and — if the
build confirms it's the last experimental-M3 user in the file — the `@OptIn(ExperimentalMaterial3Api::class)`
annotations.

**Call it once, not per-branch.** Today `TopOverlay` is invoked twice — separately in the Empty and
Loaded arms of the `when`. Hoist a single `LibraryTopBar` call to the outer `Box` level, gated
`if (uiState !is LibraryUiState.Loading)` (Loading still shows only the spinner, no chrome). One stable
call site de-dupes the two invocations and gives the morph's shared-content state a single anchor across
the Empty↔Loaded swap. `onManageLibraries` is null unless `Loaded`; `matchCount` comes from `Loaded`.

### Focus, keyboard, back

Inside `LibraryTopBar`: a `FocusRequester`; `LaunchedEffect(searchActive) { if (searchActive) focusRequester.requestFocus() }`
(requested once the active branch is composed); `onSearch` hides the IME via
`LocalSoftwareKeyboardController` (results are already live, so Search just dismisses the keyboard);
`BackHandler(enabled = searchActive) { onSearchClose() }` replaces the `DockedSearchBar.onActiveChange`
path. The **Empty** state also renders the overlay (with `matchCount = null`), so the field must behave
there too — it does, since search is independent of whether any series exist.

### Match count plumbing

In `LibraryScreenContent`, pass
`matchCount = (uiState as? LibraryUiState.Loaded)?.takeIf { it.searchQuery.isNotBlank() }?.series?.size`
into `LibraryTopBar`. No new state, no VM change — `series.size` already reflects the filtered result.

### Strings

Add `library_search_clear_desc` ("Clear search") and a `library_search_match_count` plural
(`%d series` / `%d series`) for the count chip's `contentDescription`. Reuse the existing
`library_search_placeholder`, `library_search_close_desc`, `library_search_icon_desc`,
`library_rescan_desc`, `manage_libraries_icon_desc`, `library_add_folder_desc`.

## Tasks

Following `docs/process.md` layering — `assembleDebug` after each layer:

1. **L1 — Design system:** add `FloatingGlassSearchField` to `FloatingGlass.kt` (+ a `@Preview` for
   resting-pill / empty-field / typing-with-count states). No behaviour wired yet. `assembleDebug`.
2. **L2 — Strings:** add `library_search_clear_desc` + `library_search_match_count` plural. `assembleDebug`.
3. **L3 — Top bar:** new `ui/library/LibraryTopBar.kt` — resting cluster on `FloatingGlass` primitives
   (labelled search pill + manage/rescan circles + accent Add FAB), active `FloatingGlassSearchField`,
   the reused-scope `AnimatedContent` morph, `FocusRequester`/IME/`BackHandler`. `assembleDebug`.
4. **L4 — Wire-up:** `LibraryScreenContent.kt` — delete `TopOverlay`, add a single hoisted
   `LibraryTopBar` call at the `Box` level gated `if (uiState !is Loading)`, thread `matchCount`
   (Loaded-only) and `onManageLibraries` (null unless Loaded); remove `DockedSearchBar` import + unused
   `ExperimentalMaterial3Api` opt-in; add a `@Preview` for the active-search Loaded state.
   `ktlintFormat`, `ktlintCheck`, `assembleDebug`.
5. **L5 — Docs + verify:** backlog entry in `comic-reader-android-plan.md` §12; full `test`; on-device
   pass (Verification below).

## Critical files

- `app/src/main/java/com/jpishimwe/yatta/ui/designsystem/FloatingGlass.kt` (new field)
- `app/src/main/java/com/jpishimwe/yatta/ui/library/LibraryTopBar.kt` (new — extracted + rewritten)
- `app/src/main/java/com/jpishimwe/yatta/ui/library/LibraryScreenContent.kt` (call sites, matchCount, imports)
- `app/src/main/res/values/strings.xml` (2 new keys)
- `docs/comic-reader-android-plan.md` (§12 backlog entry)

## Open questions

None blocking. Two small judgment calls, with recommendations:

1. **Resting search: labelled pill vs. bare icon.** The mock uses a labelled "Search" pill (the
   "pill that grows"). On a compact phone with manage + rescan circles + Add FAB the row could crowd.
   *Recommend* the labelled pill (Yatta is tablet-first — width is usually ample), degrading to an
   icon-only `FloatingGlassCircle` on compact widths so the row never overflows.
2. **Migrate manage/rescan to `FloatingGlass` now, or search-only?** *Recommend* migrating them in this
   pass — it's the same code path, closes a tracked debt, and a mixed cluster (one glass pill beside two
   legacy translucent circles) would look worse than either extreme.

## Dependencies

None new. `SharedTransitionLayout`/`sharedBounds` (already used app-wide for cover→reader),
`FloatingGlass`, `Motion`, `LocalReducedMotion`, `LocalSharedTransitionScope`, `BasicTextField`, and
`BackHandler` are all already in the project. No version bumps.

## Verification

- `assembleDebug` after each layer; `ktlintFormat` / `ktlintCheck` clean; `test` passes (no new unit
  logic — the only computed value, `matchCount`, is `series.size`).
- **Manual (on device):**
  - Tap search → the pill **morphs** open into the full-width glass field; keyboard shows and the field
    is focused.
  - Type → grid filters live; the accent count chip shows the match total; the clear (×) empties the
    query and keeps focus.
  - `ImeAction.Search` dismisses the keyboard without losing the query/results.
  - System back closes search (returns to the cluster) before leaving the screen.
  - The field's flat-glass fill reads like the reader chrome (same material/border/shadow), not the old
    grey Material bar; the manage/rescan controls match.
  - Search works from the **Empty** state (no series) — field opens, typing is inert-but-clean.
  - **Reduced motion** ("Remove animations" on): open/close is a clean crossfade/instant with no
    stretch, no jank.