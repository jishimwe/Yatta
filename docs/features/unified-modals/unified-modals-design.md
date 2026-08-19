---
type: design
feature: unified-modals
status: implemented
tags:
  - type/design
  - status/implemented
  - feature/unified-modals
---

# Unified Modals — Design

## Overview

Every modal in the app now renders through one in-window glass host (`GlassModalHost`) instead of
Material's separate-platform-window `ModalBottomSheet` / `AlertDialog`, carrying the same live Haze
blur as the reader chrome. On top of that host, a long-pressed comic opens a single combined sheet
— `ComicSheet` — that replaces both `CoverActionsSheet` (comic case) and the standalone
`MetadataEditSheet`: view the comic's detail, act on it (mark read/unread, set-as-series-cover,
convert), and edit its metadata inline, with per-field locks that shield a value from the next
MangaDex auto-fetch and a reset-to-fetched affordance once one has run. All seven stages in the plan
shipped in one pass; see Known gaps for what still needs a device.

## What was built

### Stage 0 — `GlassModalHost` (the material)

- `ui/designsystem/GlassModalController.kt` — one slot each for the open sheet/dialog (`show`/
  `dismiss`), holding a shared `HazeState`. `LocalGlassModalController` + `requireGlassModalController()`.
- `ui/designsystem/GlassModalHost.kt` — mounted once at `YattaNavHost`, wrapping the `NavHost` +
  reader overlay `Box`. Tags that content as the haze source; draws `controller.sheet`/`.dialog`
  above it; applies `hideFromAccessibility` semantics to the content behind while a modal is open.
- `ui/designsystem/GlassSheet.kt` — the bottom-sheet shell: scrim, drag-to-dismiss, `PredictiveBackHandler`,
  IME/nav-bar insets, `floatingGlassSurface` material. Drag-to-dismiss is a small self-contained
  `SheetDismissState` (progress float + `animate` for release/predictive-back settle) — the same
  *technique* as the reader's `ReaderGestureState.exitProgress`, not a reuse of that class, which
  also owns grid-vs-dismiss disambiguation this generic sheet doesn't need.
- `ui/designsystem/GlassDialog.kt` — the short floating plinth: centered, inset, glass material, no
  drag (dismissed by its own buttons, the scrim, or predictive back).
- `ui/designsystem/YattaBottomSheet.kt` / `YattaDialog.kt` — rewritten as thin wrappers: they
  register their content with the controller (`SideEffect { controller.showSheet { GlassSheet(...) } }`)
  instead of opening a platform window. Every existing caller (`YattaActionSheet`, `CoverActionsSheet`,
  `PageActionsSheet`, `ManageLibrariesSheet` + its confirm dialog, `MetadataMatchSheetContent`)
  inherited the host with **no call-site changes**.
- `SheetAction` / `ManageLibrariesSheet`'s `ListItem` / `SheetHeader` — recolored to
  `GlassContentColor`/`GlassMutedColor` (glass sits over live app content now, not the flat
  `#15171C` `surfaceContainer` those tokens were tuned for).
- **Bug caught and fixed inline**: `GlassSheet`/`GlassDialog` didn't provide `LocalContentColor`
  over their content — a `Text()` with no explicit color would have resolved to whatever the
  caller's ancestor happens to provide (often black, the same trap `[[polish-17-utility-surfaces-design]]`
  hit before). Both now wrap `content()` in `CompositionLocalProvider(LocalContentColor provides GlassContentColor)`,
  matching `FloatingGlassCircle`/`Pill`/`Panel`'s existing pattern.

### Stages 1–2 — the combined comic sheet (`ui/comic/`, new package)

- `ComicSheet.kt` — entry point: assisted-injected VM in a `rememberScopedViewModelStoreOwner`-scoped
  store, shown via `YattaBottomSheet`.
- `ComicSheetViewModel.kt` — evolved from the retired `MetadataEditViewModel`: same load/save logic
  (overlay-preserve rule, SAF write-permission gate), plus the actions `CoverActionsSheet` used to
  delegate to `SeriesDetailViewModel` for (mark read/unread, set-as-series-cover, convert), now owned
  directly so the sheet is self-sufficient from just a `comicId` — needed for stage 6's reader entry
  point, which has no `SeriesDetailViewModel` to borrow them from. `getComicWithProgressById` stays
  subscribed for the sheet's lifetime (not `.first()`), so a mark-read tap reflects immediately; the
  metadata/series-name/convertible-format/locks/fetched-json loads are one-shot, run once on arrival.
- `ComicSheetState.kt` — `ComicSheetMode` (View/Edit), `ComicMetadataForm` (this sheet's own,
  independent of the retired `ui.metadata.MetadataEditForm`), `ComicSheetUiState.Loaded` (form +
  `formSnapshot` + `lockedFields` + `lockedFieldsSnapshot` + `fetchedValues`, `isDirty` derived from
  both the form and the lock set differing from their snapshot), pure `changedFields`/`fetchedFieldValues`.
- `ComicSheetContent.kt` / `ComicSheetViewSections.kt` (chips/credits/file-facts) / `ComicSheetFieldSections.kt`
  (edit-mode Identity/Credits/Reading, ported from the retired `MetadataFieldSections`) /
  `ComicSheetEditBody.kt` / `ComicSheetActionRow.kt` — split across files to stay under the 300-line
  cap. View mode is an editorial detail card (cover-seed header, summary, fact chips, credits grid,
  file-facts strip, action rows); Edit mode swaps the body for the field form with a Cancel/Save row,
  Save disabled while clean.
- **`SeriesDetailGrid`'s comic long-press now opens `ComicSheet` directly**, replacing
  `CoverActionsSheet` + the separate `MetadataEditSheet`. That made `SeriesDetailViewModel`'s
  `markComicRead`/`markComicUnread`/`setAsSeriesCover`/`startConvert`/`convertibleComicIds` dead code
  (nothing else called them) — removed, along with their test file's coverage, which now lives in
  `ComicSheetViewModelTest`.
- **The retired manual editor is fully deleted**, not just unwired: `ui/metadata/MetadataEditSheet.kt`,
  `MetadataEditSheetContent.kt`, `MetadataEditViewModel.kt`, `MetadataFieldSections.kt`, and
  `MetadataEditViewModelTest.kt`. This was pulled forward from stage 6 into stage 2 — once edit mode
  landed, those files had no remaining caller, and leaving them as dead weight until stage 6 would
  have been exactly the "half-finished implementation" CLAUDE.md warns against.

### Stage 3 — per-field locks (Room `3 → 4`)

- `model/MetadataField.kt` (new) — the field enum **moved out of `ui.comic`/`ui.metadata` into
  `model/`**, because `data/metadata/write/MetadataApplier` (the fetch overlay) needed the same type
  the UI's lock toggles use, and a data-layer file can't depend on a UI package. Carries
  `serializeLockedFields()`/`toLockedFields()` (comma-joined `MetadataField` names).
  `@Serializable` so it rides inside `MetadataWriteItem`.
- `data/local/Migrations.kt` — `MIGRATION_3_4`: `comics.locked_fields TEXT NOT NULL DEFAULT ''`,
  `series.fetched_json TEXT` (nullable). `YattaDatabase` → `version = 4`, registered in
  `DatabaseModule`. Schema exported to `app/schemas/.../4.json`.
- `ComicDao.getLockedFields`/`setLockedFields`, `LibraryRepository` wrappers.
  `ComicDao.upsertComic`'s existing `existing.copy(...)` re-upsert pattern **already** preserves
  `locked_fields` correctly — it was never listed in that `.copy()`'s overridden fields, so it falls
  through to `existing.lockedFields` for free. Verified with a regression test rather than needing a
  code change.
- `MetadataApplier.buildComicMetadata` takes locks via `MetadataWriteItem.lockedFields`: a locked
  field always keeps `existing`, never the fetched value. `Volume`'s lock also gates
  `issueNumber`/`count` (the applier already ties Number to the matched Volume and derives Count from
  the same match, so locking Volume without shielding those two would still visibly change on the
  next fetch). `MetadataWriteWorker` re-reads locks from Room fresh per item — not baked into the
  serialized plan JSON — so a lock toggled after the plan was built still takes effect.
- `ComicSheetFieldSections.kt` — every field row gets a lock/unlock icon toggle (`YattaIcons.Lock`/
  `LockOpen`, pulled from `phosphor-icons/core` at the app's pinned commit, matching the existing
  vendoring convention).

### Stage 4 — reset-to-fetched

- `LibraryRepository.reconcileSeriesMetadata` gains a `fetchedJson` parameter, always overwritten
  (unlike locks — "what the last fetch returned" means the *last* one). `MetadataWriteWorker` passes
  `Json.encodeToString(SeriesMetadata.serializer(), plan.series)`.
- `ComicSheetViewModel` deserializes it and maps it through `fetchedFieldValues()` — the same field
  set `MetadataApplier` itself overlays (Series/Summary/Writer/Penciller/Genre/Year), so "diverges
  from fetched" means the same thing here as it does to that overlay. Volume/Count are per-comic,
  explicitly out of scope for v1 per the plan's §8 risk note.
- `ComicSheetFieldSections.kt` — a reset (↺, `YattaIcons.Refresh`) button appears next to a field
  only when it has a fetched value **and** the field's current value diverges from it.

### Stage 5 — motion

- `ComicSheetContent.kt`'s View↔Edit body swap is an `AnimatedContent` (fade + vertical slide,
  `Motion.effects`/`Motion.spatialIntOffset`), collapsing to a 150ms fade under `LocalReducedMotion`.
  `transitionSpec` isn't a `@Composable` context, so this hand-mirrors `YattaTransitions.chromeIn/Out`
  rather than calling them.
- **The title FLIP**: `ComicSheetTitleFlip` is its own `AnimatedContent` in the header, keyed on
  mode — a crossfade (`Motion.effects`) plus a `SizeTransform` using `Motion.effectsIntSize`
  ("size interpolation paired with effects-speed fades" — built for exactly this) between the
  display headline `Text` and an inline Title `YattaField`. **Title moved out of the Identity
  section's field list entirely** — it's "the one element that shares identity across modes," so it
  lives in the header, not duplicated in both places. It loses its lock toggle in that move, which is
  a wash rather than a regression: `MetadataApplier` never overlays Title from a fetch
  (`title = existing?.title`, unconditionally), so a Title lock was already inert.
- **Staggered reveal**: `ComicSheetEditBody` reveals its three sections (Identity, Credits, Reading)
  one after another (40ms apart) via `AnimatedVisibility` on entering edit, rather than staggering
  all ten individual fields — section granularity reads as the same "assembling" motion without ten
  separately-timed reveals to tune and verify. Collapses to all-at-once under reduced motion.
- The optional cover shared-element flight into the sheet header (D6, "only if it composes cleanly
  from every entry point") was **not** attempted — the sheet now has three entry points (series
  detail, and stage 6 added the reader), and verifying a shared-element flight composes cleanly
  across all of them needs on-device checking this session couldn't do. Keyless fade-through (the
  existing cover-seed header treatment) stays.

### Stage 6 — routing the rest through the host

- **Already true by construction**: `ManageLibrariesSheet` + its confirm `YattaDialog`, and
  `MetadataMatchSheetContent`, all build on `YattaActionSheet`/`YattaBottomSheet`/`YattaDialog`, so
  they inherited the host at stage 0 with no further changes. Grepped the app for any remaining
  direct `ModalBottomSheet(`/`AlertDialog(` call — none.
- `PageActionsSheet` gains a "Comic info…" row (`PageAction.ComicInfo`), enabled only when the reader
  has resolved a Room id for the open comic. `ReaderUiState.Loaded.comicId` is populated in
  `ReaderViewModel.resolveNeighbours` — which already fetches the `Comic` row (and had a
  `currentComicDbId` private field) to compute `seriesVolumeLabel` — so this is one new field on an
  existing lookup, not a new query. `ReaderScreenContent`'s `LoadedReader` holds `showComicInfo` and
  renders `ComicSheet(comicId, onDismiss)` alongside `PageActionsSheet`.
- The retired `MetadataEditSheet` deletion (originally scoped to this stage) had already happened in
  stage 2 — see above.

## Design decisions

- **`MetadataField` lives in `model/`, not `ui.comic`.** The plan's Stage 3 bullet ("`MetadataWriteItem`
  gains `lockedFields: Set<MetadataField>`") implied this without saying it outright: a data-layer
  file (`MetadataApplier`) can't import a UI-layer enum without inverting the architecture's
  dependency direction. `ComicMetadataForm` (the edit buffer) stayed in `ui.comic` — it's a pure UI
  concern with no data-layer reader.
- **Every field gets a lock toggle, including Title/Publisher**, even though those two are currently
  inert (`MetadataApplier` never overlays them from a fetch). A UI where "some fields can be locked
  and some silently can't" is worse than a toggle that's occasionally a no-op; the inertness is
  documented at the one call site that matters (`MetadataApplier`'s own doc comment) rather than
  hidden by omitting the affordance.
- **`SeriesDetailViewModel`'s action methods were deleted, not deprecated.** `comicCoverActions`'s
  `CoverAction.EditMetadata` case and its sheet-opening plumbing are also gone from `SeriesDetailGrid`/
  `SeriesDetailScreenContent`/`SeriesDetailScreen`. This is a direct, required consequence of D2
  ("[the combined sheet] replaces the series-detail volume long-press"), not a drive-by refactor —
  leaving the old bubble-up path would have been genuinely dead code sitting next to its own
  replacement.
- **Locked-field reads in `MetadataWriteWorker` are live, not plan-baked.** `MetadataWriteItem.lockedFields`
  serializes as empty in the plan JSON; the worker re-reads Room per item right before applying. A
  lock toggled between "confirm match" and the worker actually running (a batch write-back can take a
  while) still takes effect — the alternative (baking locks into the plan at build time) would silently
  ignore a lock the user set in the gap.
- **The comic-sheet edit path and the auto-fetch overlay path independently re-derive the same
  field-lock semantics** (`ComicSheetViewModel`'s dirty/lock state vs. `MetadataApplier`'s per-field
  `in locked` checks) rather than sharing one function, because they operate on different shapes
  (`ComicMetadataForm` strings vs. `ComicMetadata` typed fields) at different layers. `MetadataField`
  is the one thing they share.

## Known gaps

- **Device verification — mostly closed, remainder in #90.** The implementing session had no
  emulator; the device pass then happened on 2026-07-18 (the wave this feature was the tail of —
  [[project-state-2026-07-18]] Addendum 2, user-confirmed), and later passes closed more of §8
  specifically: rotation/resize survival with a modal open and live re-anchoring to the gear's new
  position (2026-08-10), keyboard inertness under an open modal plus the pager reclaiming its keys on
  close (2026-08-13), and focus/TalkBack behaviour on sheet rows (#27). Still unseen, and now in
  #90: IME insets riding the edit form above the keyboard, predictive-back cancel/commit, and
  drag-to-dismiss feel. `MigrationTest`/`DaoTest` were written-but-unrun here; both have run on the
  Gradle Managed Device since 2026-08-02 ([[test-layer-design]]).
- **The optional cover shared-element flight into the sheet header was not built** — *no issue:
  deliberate* (see Stage 5). The header still uses the keyless cover-seed treatment it always had.
- **Bulk "lock across series" and a series-level fetched-snapshot diff** stay out of scope — *no
  issue: per the plan's own §9.*
- **Folder comics (`FORMAT_FOLDER`) against the combined sheet and its locks → #90.** Flagged in the
  plan's §8 as worth verifying and never exercised.
