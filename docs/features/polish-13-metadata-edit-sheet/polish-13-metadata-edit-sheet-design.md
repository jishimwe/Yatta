---
type: design
feature: polish-13-metadata-edit-sheet
status: superseded
tags:
  - type/design
  - status/superseded
  - feature/polish-13-metadata-edit-sheet
  - polish-backlog
---

# Metadata Edit Sheet — Design

> ⚠️ **Superseded (2026-07-18) by [[unified-modals-design]].** The `MetadataEditSheet` described
> below was deleted; its editor became `ComicSheet`'s edit mode (`ComicSheetEditBody`). Kept as
> history — read it for *why* the editor became a sheet, not for what the code does now.

## Overview

The manual metadata editor is no longer a full-page nav destination. `MetadataEditSheet` opens
inline over `SeriesDetailScreen` as a near-full-height `ModalBottomSheet` — the same family as
`CoverActionsSheet` / `ManageLibrariesSheet` — with its ten fields regrouped into three sections
(Identity, Credits & details, Reading) and a segmented Unset/LTR/RTL control replacing the old
cycling `FilterChip`. `Routes.METADATA_EDIT` is gone; `MetadataEditViewModel` is now
assisted-injected on `comicId` and lives in a new reusable scoped `ViewModelStoreOwner` instead of
reading a nav-arg `SavedStateHandle`.

## What was built

- `ui/metadata/MetadataEditViewModel.kt` — `@HiltViewModel(assistedFactory = Factory::class)` with
  an `@AssistedInject` constructor taking `@Assisted comicId: Long` (the `SavedStateHandle` param is
  gone); nested `@AssistedFactory interface Factory { fun create(comicId: Long): MetadataEditViewModel }`.
  `MetadataEditEvent.ToggleReadingDirection` became `ReadingDirectionSelected(ReadingDirection?)`;
  `toggleDirection()` became `selectDirection(direction)` — the segmented control sets the direction
  directly instead of cycling through it.
- `ui/designsystem/ScopedViewModelStoreOwner.kt` (new) — `rememberScopedViewModelStoreOwner(key)`
  returns a `ViewModelStoreOwner` with its own `ViewModelStore` (cleared via `DisposableEffect(key)`
  on dispose), so every sheet open for a given key gets a genuinely fresh ViewModel instead of a
  stale one cached in the screen's own back-stack-entry store. See Design decisions for why this
  needed more than the plan's one-paragraph sketch.
- `ui/metadata/MetadataEditSheet.kt` (new) — acquires the ViewModel via
  `hiltViewModel<MetadataEditViewModel, MetadataEditViewModel.Factory>(viewModelStoreOwner = rememberScopedViewModelStoreOwner(comicId), creationCallback = { it.create(comicId) })`;
  same dismiss-on-saved `LaunchedEffect` shape as the old screen's `onBack()`.
- `ui/metadata/MetadataEditSheetContent.kt` (new) — `ModalBottomSheet` with a
  `Column(Modifier.fillMaxHeight(0.92f))`: a header row (40dp cover thumbnail, live
  title/series from the in-progress form, close `IconButton`), a `HorizontalDivider`, a
  `weight(1f)` scrollable body calling into the three sections, an always-visible inline error
  `Text`, and a sticky Cancel/Save footer row outside the scroll.
- `ui/metadata/MetadataFieldSections.kt` (new) — `IdentitySection` (Title, Series, Issue + Volume
  row), `CreditsSection` (Writer, Penciller, Genre, Publisher + Year row, Summary), `ReadingSection`
  (`SingleChoiceSegmentedButtonRow` of 3 `SegmentedButton`s). Split out from
  `MetadataEditSheetContent.kt` pre-emptively per the plan's stated budget check, keeping both files
  well under the 300-line cap.
- `ui/metadata/MetadataEditScreen.kt` / `MetadataEditScreenContent.kt` — deleted.
- `ui/library/SeriesDetailScreen.kt` — dropped the external `onEditMetadata` param; now owns
  `var editMetadataComicId by remember { mutableStateOf<Long?>(null) }`, passes
  `onEditMetadata = { cwp -> editMetadataComicId = cwp.comic.id }` into
  `SeriesDetailScreenContent` (whose signature is unchanged), and renders `MetadataEditSheet`
  alongside it when non-null.
- `ui/navigation/YattaNavHost.kt` — removed `Routes.METADATA_EDIT` / `metadataEdit()` / its
  `composable{}` / the `MetadataEditScreen` import / the `onEditMetadata` `navigate(...)` lambda.
  `Routes.ARG_COMIC_ID` stays (shared with the still-live `PAGES` route).
- `strings.xml` — `metadata_edit_direction_{unset,ltr,rtl}` repurposed from full sentences
  ("Reading direction: LTR") to terse segment labels ("LTR"); added `metadata_edit_cancel`,
  `metadata_edit_close_desc`, `metadata_edit_section_{identity,credits,reading}`.
- `MetadataEditViewModelTest.kt` — drops the `SavedStateHandle` mock, constructs the VM directly
  with `comicId = 1L`; the toggle-cycle test became
  `` `selecting a reading direction updates the form directly` `` asserting three direct
  `ReadingDirectionSelected` calls (Rtl → Ltr → null) instead of cycling.

## Design decisions

- **The scoped owner also implements `HasDefaultViewModelProviderFactory`, delegating to the
  screen's real owner — the plan's sketch didn't call this out, and it's load-bearing.** Reading the
  actual `androidx.hilt:hilt-navigation-compose:1.2.0` source
  (`createHiltViewModelFactory`) showed that the assisted-injection `hiltViewModel()` overload only
  wraps a Hilt-aware factory around `viewModelStoreOwner.defaultViewModelProviderFactory` when the
  owner passed in implements `HasDefaultViewModelProviderFactory`; otherwise it passes `factory =
  null` all the way down to `ViewModelStoreOwner.get()`, which falls back to
  `ViewModelProvider.create(this)` — a plain reflective factory that has no idea `MetadataEditViewModel`
  needs an assisted-inject constructor, and would crash on first use. A bare
  `object : ViewModelStoreOwner { override val viewModelStore = ... }` (what the plan's prose
  describes) would have hit exactly that. The fix: `ScopedViewModelStoreOwnerImpl` keeps its own
  `ViewModelStore` but delegates `defaultViewModelProviderFactory` /
  `defaultViewModelCreationExtras` to the enclosing `NavBackStackEntry` (via
  `LocalViewModelStoreOwner.current`), so Hilt's DI graph still resolves correctly while the
  ViewModel instance itself stays scoped to `comicId`.
- **Header shows the live form values, not the original loaded comic's fields.** `form.title` /
  `form.series` update as the user types, so the sheet's header doubles as a lightweight "what
  you're about to save" preview rather than a static identity label.
- **No `@Preview`s on `MetadataEditSheetContent`.** Matches `CoverActionsSheet` /
  `ManageLibrariesSheet` — no sibling sheet built on `ModalBottomSheet` has a preview in this
  codebase (the dialog/popup machinery underneath doesn't render usefully in static preview mode).
- **Both non-blocking Open Questions resolved per the plan's own recommendation**: terse segment
  labels ("Unset"/"LTR"/"RTL", relying on the "Reading" section header for context) over the
  friendlier long-form alternative; Summary stayed inside Credits & details rather than getting a
  fourth section.

## Known gaps

- **Moot — the sheet this doc describes no longer exists.** *No issue.* `MetadataEditSheet` was
  retired on 2026-07-18 and folded into the `ComicSheet`'s edit mode ([[unified-modals-design]]),
  which is why this doc is `superseded`. Its unrun manual checklist (reopening the editor after
  Cancel; long-press → Edit metadata over the dimmed grid; Save updating the grid without a rescan)
  went with it: the equivalent flows in the combined sheet were device-verified on 2026-07-18 and
  again in the 2026-07-19 polish-18 pass, including the lock glyph staying fixed under live typing.
