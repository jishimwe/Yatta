---
type: plan
feature: polish-13-metadata-edit-sheet
status: superseded
tags:
  - type/plan
  - status/superseded
  - feature/polish-13-metadata-edit-sheet
  - polish-backlog
---

# Metadata Edit Sheet — Plan

> ⚠️ **Superseded (2026-07-18) by [[unified-modals-plan]].** `MetadataEditSheet` shipped, then was
> deleted and folded into `ComicSheet`'s edit mode. Kept as history — nothing here describes code
> that still exists.

> Ad hoc (2026-07-06): a design-review pass proposed three modal treatments for `MetadataEditScreen`
> (Grouped Sheet / Tabbed Editor / Property List + Micro-edit). **Option A, Grouped Sheet, was
> selected**: a near-full-height `ModalBottomSheet` with fields grouped into Identity / Credits &
> details / Reading sections, opened inline from `SeriesDetailScreen` instead of pushed as a full-page
> destination.

## Context

`MetadataEditScreen` is Yatta's only metadata-editing surface still built as a full-page nav
destination (`Routes.METADATA_EDIT = "metadata/edit/{comicId}"`) — a `Scaffold` + `TopAppBar` wrapping
a flat `LazyColumn` of ten identical `TextField`s (Title → Year) and a single `FilterChip` cycling
reading direction, reached by popping the user off `SeriesDetailScreen` entirely. Every sibling
action — `CoverActionsSheet`, `PageActionsSheet`, `ManageLibrariesSheet` — is instead a
`ModalBottomSheet` composed inline over the screen that opened it, keeping the surrounding
library/cover in view. This plan brings the metadata editor into that family: same fields, same
`MetadataEditViewModel` load/save pipeline, new sheet chrome and section grouping, no nav destination.

The one genuine wrinkle: unlike the other three sheets (stateless, driven entirely by their parent's
already-injected ViewModel), `MetadataEditSheet` needs its **own** async load/save pipeline (opening
the comic's `ComicSource`, reading/writing `ComicInfo.xml`) — today that lives in a dedicated
`@HiltViewModel` that gets its `comicId` from nav-arg `SavedStateHandle`. Removing the nav destination
removes that mechanism, so the DI layer below replaces it with assisted injection plus a small,
reusable scoped-`ViewModelStoreOwner` helper (see Approach).

## Scope

**Included:**
- Convert `MetadataEditScreen`/`MetadataEditScreenContent` into `MetadataEditSheet`/
  `MetadataEditSheetContent` — a `ModalBottomSheet` opened from `SeriesDetailScreen`'s existing
  `CoverActionsSheet` → *Edit metadata* action, matching the sibling-sheet convention exactly
  (state-hoisted, rendered outside `Scaffold`).
- Reorganize the same ten fields into three `SectionHeader`-labeled groups: **Identity** (Title,
  Series, Issue + Volume), **Credits & details** (Writer, Penciller, Genre, Publisher + Year,
  Summary), **Reading** (a 3-way segmented Unset/LTR/RTL control replacing today's cycling
  `FilterChip`).
- Cover thumbnail + title/series header row, close button, sticky Cancel/Save footer, inline error
  text above the footer (always visible, not buried in scroll).
- `MetadataEditViewModel`: assisted-injected `comicId` (drop `SavedStateHandle`),
  `ToggleReadingDirection` → `ReadingDirectionSelected(ReadingDirection?)` for the new segmented
  control.
- A small reusable `rememberScopedViewModelStoreOwner` helper in `ui/designsystem/` — the mechanism
  that gives the sheet's ViewModel a correct, per-open lifecycle (see Approach).
- Remove the `metadata/edit/{comicId}` nav route and `SeriesDetailScreen`'s external `onEditMetadata`
  callback param (the screen becomes self-contained for this action).
- A backlog entry added to `docs/comic-reader-android-plan.md` §12.

**Excluded:**
- Any change to the auto-fetch match/review flow (`MetadataMatchScreen`) — untouched, stays a
  full-page destination; it shares no code with this editor today and none is being introduced.
- Any `ComicMetadata` schema/field changes (`count`, `web`, `ageRating`, `languageIso` stay unexposed,
  same as today). No Room migration — this is a UI/navigation-only change.
- Fixing pre-existing test gaps unrelated to this change (the no-write-permission path, the
  `UnsupportedFormat` branch) — out of scope, no drive-by coverage additions.
- Options B (Tabbed Editor) and C (Property List + Micro-edit) from the design review — kept as
  documented future directions, not built now.

## Approach

### Why a scoped ViewModelStoreOwner, not a disguised nav destination

The rejected alternative was keeping `MetadataEditScreen` as a real Compose-Navigation destination but
re-skinning it to *look* like a bottom sheet (a `dialog()` builder with slide-up content). That would
preserve today's `SavedStateHandle`-fed `comicId` for free, but it doesn't get `ModalBottomSheet`'s
actual drag/predictive-back mechanics; Compose Navigation has no `bottomSheet()` destination type in
this project's dependency set (accompanist-navigation-material is deprecated and absent — reintroducing
it would be a heavier, one-off dependency); and it would leave this sheet architecturally different
from its three siblings for no good reason.

Instead:

1. **`MetadataEditViewModel`** — `@AssistedInject constructor(@Assisted private val comicId: Long, ...)`
   (drop `SavedStateHandle`, its only prior use), plus
   `@AssistedFactory interface Factory { fun create(comicId: Long): MetadataEditViewModel }`. Hilt 2.59 /
   `hilt-navigation-compose` 1.2.0 (already pinned, no version bump) support this via
   `hiltViewModel<VM, VMF>(viewModelStoreOwner, key, creationCallback)`. The assisted-inject mechanism
   itself is already proven in this codebase for `HiltWorker`s (`MetadataWriteWorker`,
   `ConvertComicWorker`, `LibraryScanWorker`) — this is its first use on a `ViewModel`.
2. **`rememberScopedViewModelStoreOwner(key: Any)`** (new,
   `ui/designsystem/ScopedViewModelStoreOwner.kt`) — `remember(key) { ViewModelStore() }` wrapped in a
   `ViewModelStoreOwner`, with `DisposableEffect(key) { onDispose { store.clear() } }`. This matters
   because `SeriesDetailScreen`'s own `ViewModelStoreOwner` (its `NavBackStackEntry`) lives for the
   whole screen visit — a plain `hiltViewModel(key = comicId.toString())` call from inside the
   conditionally-composed sheet would cache the VM instance in *that* shared store forever: never
   cleared on dismiss, and worse, reopening the editor for the same comic later in the same visit would
   rehydrate the stale instance — including a stale `saved = true`, which combined with the
   dismiss-on-saved `LaunchedEffect` would instantly auto-close the sheet the moment it reopened. The
   scoped owner's `DisposableEffect` fires exactly when the sheet leaves composition (dismissed), so
   every open gets a genuinely fresh VM and the old one is properly `onCleared()`. Built as reusable
   infrastructure (not metadata-specific) since the next sheet that needs its own ViewModel will hit the
   same problem.
3. **`MetadataEditSheet.kt`**: `val owner = rememberScopedViewModelStoreOwner(comicId)`;
   `val viewModel: MetadataEditViewModel = hiltViewModel(viewModelStoreOwner = owner, creationCallback = { factory: MetadataEditViewModel.Factory -> factory.create(comicId) })`;
   same `LaunchedEffect(uiState) { if (Loaded && saved) onDismiss() }` shape as today's `onBack()`.

### Entry-point rewire

`SeriesDetailScreen.kt` stops taking `onEditMetadata` as an external param (it no longer needs to
bubble up to nav) and becomes self-contained: `var editMetadataComicId by remember { mutableStateOf<Long?>(null) }`,
passes `onEditMetadata = { cwp -> editMetadataComicId = cwp.comic.id }` into
`SeriesDetailScreenContent` (whose own signature is **unchanged** — it just calls back), and renders
`editMetadataComicId?.let { id -> MetadataEditSheet(comicId = id, onDismiss = { editMetadataComicId = null }) }`
alongside the content call. Only `comicId: Long` crosses this boundary — title, series name, and cover
thumbnail for the sheet's header all come from `Loaded.comic` once the VM loads it
(`Comic.coverThumbPath` is already on the object), so no extra data needs threading through.

`YattaNavHost.kt`: delete `Routes.METADATA_EDIT` / `Routes.metadataEdit()` / its `composable{}`
registration / the `MetadataEditScreen` import / the `onEditMetadata = { cwp -> navController.navigate(...) }`
lambda. **Leave `Routes.ARG_COMIC_ID` alone** — it's shared with the still-live `PAGES` route
(`library/series/{seriesId}/pages/{comicId}`). Confirmed via grep: exactly 3 references to
`MetadataEditScreen`/`METADATA_EDIT` in the whole app (the two files being renamed + the nav host) — no
deep links, shortcuts, or tests depend on the route.

### Sheet content

`MetadataEditSheetContent.kt`: `ModalBottomSheet(onDismissRequest = onDismiss)` with the default M3
drag handle. Header row: ~40dp cover thumbnail (`AsyncImage(model = comic.coverThumbPath)`,
`YattaShapes.cover`), title + series subtitle, circular close `IconButton` (`YattaShapes.action`).
Below: a plain `Column(Modifier.weight(1f).verticalScroll(rememberScrollState()))` — **not**
`LazyColumn` (only ~10 known fields; a plain `Column` is far more natural than fighting
`LazyListScope`'s `item{}` DSL for heterogeneous section headers + 2-column rows) — holding the three
`SectionHeader`-labeled groups described in Scope. Inline error `Text` sits above the footer, always
visible. Sticky footer **outside** the scrollable column (`docs/style-guide.md`: "give the scrolling
content `weight(1f)` so the button stays pinned"): `TextButton` "Cancel" → `onDismiss()` directly,
`Button` "Save" → `onEvent(Save)`, `enabled = !isSaving`. Every dismiss path (Close, Cancel,
Save-success, scrim tap, back gesture) calls `onDismiss()` directly with no `sheetState.hide()`
animate-then-clear dance — matching `CoverActionsSheet`'s existing convention rather than introducing a
different one.

Budget check: three section groups + header + segmented control + footer will likely exceed the old
flat version's 171 lines and may approach the project's 300-line-per-file guideline. If it does, split
the three section bodies into a private `MetadataFieldSections.kt` (or similar) rather than let one file
grow past the cap.

### Strings

Repurpose the three existing `metadata_edit_direction_{unset,ltr,rtl}` keys (currently full sentences
like "Reading direction: LTR", used only in the file being rewritten — confirmed via grep) into short
segment labels ("Unset"/"LTR"/"RTL"); add `metadata_edit_cancel`, `metadata_edit_close_desc`,
`metadata_edit_section_identity`, `metadata_edit_section_credits`, `metadata_edit_section_reading`.

## Tasks

Following `docs/process.md`'s layering convention — `assembleDebug` after each layer:

1. **L1 — Dependencies:** none needed; `hilt-navigation-compose` 1.2.0 already supports the assisted
   `hiltViewModel` overload used here. Confirm via `assembleDebug`.
2. **L2 — Models/domain:** `MetadataEditViewModel.kt` — replace `MetadataEditEvent.ToggleReadingDirection`
   with `ReadingDirectionSelected(ReadingDirection?)` (data-only change). `assembleDebug`.
3. **L3 — DI + ViewModel:**
   - `MetadataEditViewModel.kt`: `@AssistedInject` constructor + `@Assisted comicId: Long`, drop
     `SavedStateHandle`, nested `@AssistedFactory interface Factory`; replace `toggleDirection()` with
     `selectDirection(ReadingDirection?)`.
   - New `ui/designsystem/ScopedViewModelStoreOwner.kt` (the `remember` + `DisposableEffect` helper).
   - `assembleDebug`.
4. **L4 — UI/wiring:**
   - New `ui/metadata/MetadataEditSheet.kt` (VM acquisition via scoped owner + `creationCallback`,
     dismiss-on-saved `LaunchedEffect`).
   - New `ui/metadata/MetadataEditSheetContent.kt` (header, 3 sections, segmented reading-direction
     row, sticky footer); delete `MetadataEditScreen.kt` + `MetadataEditScreenContent.kt`.
   - `ui/library/SeriesDetailScreen.kt`: drop `onEditMetadata` param, add `editMetadataComicId` state,
     render `MetadataEditSheet`.
   - `ui/navigation/YattaNavHost.kt`: remove `METADATA_EDIT`/`metadataEdit()`/its `composable{}`/import/
     the `navigate(...)` lambda (leave `ARG_COMIC_ID`).
   - `res/values/strings.xml`: repurpose 3 `metadata_edit_direction_*` keys, add the 5 new keys.
   - `assembleDebug`.
5. **L5 — Tests:** `MetadataEditViewModelTest.kt` — drop the `SavedStateHandle` mock, construct the VM
   directly with `comicId = 1L`, replace the cycle test with 2–3 `ReadingDirectionSelected` assertions.
   `ktlintFormat`, `ktlintCheck`, `test`.

### Critical files
- `app/src/main/java/com/jpishimwe/yatta/ui/metadata/MetadataEditViewModel.kt`
- `app/src/main/java/com/jpishimwe/yatta/ui/metadata/MetadataEditSheet.kt` (new)
- `app/src/main/java/com/jpishimwe/yatta/ui/metadata/MetadataEditSheetContent.kt` (new)
- `app/src/main/java/com/jpishimwe/yatta/ui/designsystem/ScopedViewModelStoreOwner.kt` (new)
- `app/src/main/java/com/jpishimwe/yatta/ui/library/SeriesDetailScreen.kt`
- `app/src/main/java/com/jpishimwe/yatta/ui/navigation/YattaNavHost.kt`
- `app/src/test/java/com/jpishimwe/yatta/ui/metadata/MetadataEditViewModelTest.kt`

## Open questions

None blocking — the one real design decision (ViewModel scoping without a nav destination) is resolved
above. Two small, non-blocking judgment calls to confirm during implementation:
1. Segmented-control label text: literal "Unset / LTR / RTL" (terse, matches the mockup) vs. friendlier
   "Not set / Left to right / Right to left" (clearer, wider). Recommend the terse form — the section
   header "Reading" already supplies context.
2. Whether the Summary field (the one multi-line field) sits inside "Credits & details" (as scoped
   above) or gets its own fourth section. Recommend keeping it in Credits & details — a fourth section
   for one field adds a scroll-stop without adding clarity.

## Dependencies

None new. `hilt-navigation-compose` is already pinned at 1.2.0 (supports the assisted `hiltViewModel`
overload used here); `ModalBottomSheet`, `SectionHeader`, `SingleChoiceSegmentedButtonRow` are all
already in the project/Material3.

## Verification

- `assembleDebug` succeeds after each layer; `ktlintFormat` / `ktlintCheck` clean; `test` passes.
- **Unit (`MetadataEditViewModelTest.kt`):** VM constructs directly with `comicId = 1L` (no more
  `SavedStateHandle` mock — simpler than today); existing load/save/error-path tests unchanged in
  intent; the `ToggleReadingDirection` cycle test becomes 2–3 direct `ReadingDirectionSelected(...)`
  assertions.
- **Manual (not unit-testable — the scoped-owner lifecycle):** open the editor for a comic, edit a
  field, hit Cancel (not Save) → reopen the same comic's editor in the same series-detail visit →
  confirm the form shows the comic's real saved data, not the discarded draft, and the sheet does
  **not** auto-dismiss on open (the stale-`saved`-flag bug this design specifically prevents). Also:
  long-press → Edit metadata → sheet opens over the dimmed series grid (context stays visible, matching
  `CoverActionsSheet`); Save writes `ComicInfo.xml` and updates the series grid without a manual rescan
  wait; the segmented reading-direction control reflects and sets Unset/LTR/RTL directly.
