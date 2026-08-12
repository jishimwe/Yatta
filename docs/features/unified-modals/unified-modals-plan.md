---
type: plan
feature: unified-modals
status: implemented
tags:
  - type/plan
  - status/implemented
  - feature/unified-modals
---

# Unified Modals — Plan

> **Status:** implemented — see [[unified-modals-design]] for what was actually built (all 7 stages
> landed in one pass) and its known gaps (no on-device verification; the optional cover
> shared-element flight wasn't built). Grew out of a design pitch (six modal treatments → the
> combined object sheet). Design exploration lives in the "Yatta modals — six treatments" artifact;
> the binding visual reference is [[design-language-plan]] and the shared-control rules are
> [[unified-controls-plan]]. Motion obeys [[motion-grounding-design]] (the six-rule grammar). This
> plan supersedes the standalone [[polish-13-metadata-edit-sheet-design]] editor.

Get every pop-up **in line**. Two deliverables:

1. **One glass host for modals** — a single **in-window** `GlassModalHost` renders sheets and dialogs
   inside the screen's own composition, so they carry the same *live* floating-glass blur as the
   reader chrome instead of Material's flat `surfaceContainer` slab in a separate dialog window. Built
   once at the scaffold; every modal routes through it.
2. **The combined object sheet** — long-pressing a comic gives you *one* surface for **view · act ·
   edit**, with per-field locks that shield a value from the next MangaDex auto-fetch. It merges
   `CoverActionsSheet` + the standalone metadata editor and retires `MetadataEditSheet`. Built on the
   host from the start.

---

## 1. Why

Yatta runs on **two materials**. Cover art wears floating glass (`FloatingGlass.kt` — blurred,
hairline-bordered chrome that hovers over the page). Every modal wears a flat
`colorScheme.surfaceContainer` `#15171C` slab on Material's default `ModalBottomSheet` / `AlertDialog`
bones (`YattaBottomSheet.kt`, `YattaDialog.kt`). The type is editorial; the container is stock. That
seam is the thing the modals "read as plain."

Separately, acting on a comic is **fragmented across two modals**: `CoverActionsSheet` (long-press
actions) and `MetadataEditSheet` (the editor), opened one after the other. And the editor still shows
a `CircularProgressIndicator` on load — the exact spinner [[design-language-plan]] §6 retired.

---

## 2. What exists today (the ground truth this plan builds on)

- **Modal containers:** `YattaBottomSheet` (thin — shape + material only) and `YattaActionSheet`
  (adds header + divider + insets) in `ui/designsystem/YattaBottomSheet.kt`; `YattaDialog` in
  `ui/designsystem/YattaDialog.kt`. Both pin `containerColor = surfaceContainer`.
- **The floating-glass recipe:** `Modifier.floatingGlassSurface(hazeState, shape)` in
  `ui/designsystem/FloatingGlass.kt` — shadow → clip → (Haze blur **or** flat `GlassFlatColor`
  fill) → hairline border. Note the **flat fallback** when `hazeState == null`.
- **The reader already does in-window live glass.** `ReaderControlSurface` / `PageTracker` tag the
  comic **page** as the Haze source and draw chrome (`FloatingGlassCircle`/`Pill`/`Panel`) with
  `hazeEffect` over it — the chrome genuinely blurs the live page. `GlassModalHost` *generalizes this
  exact pattern* to modals over any screen. It is not new tech in this app.
- **Dismiss gestures already exist.** Drag-to-dismiss and `PredictiveBackHandler` shipped in Reader
  Gestures — the host reuses them instead of reinventing them.
- **The sheets to bring in line:** `CoverActionsSheet` (`ui/library/`), `PageActionsSheet`
  (`ui/reader/`), `ManageLibrariesSheet` (`ui/library/`), `MetadataMatchSheetContent`
  (`ui/metadata/`), `MetadataEditSheetContent` + `MetadataEditSheet` (`ui/metadata/`), and the one
  `YattaDialog`.
- **Metadata is file-resident, not Room.** `ComicEntity` (`data/local/ComicEntity.kt`) stores only
  `title`, `series_name`, `issue_number`, `format`, `page_count`, `cover_thumb_path`. The **rich**
  fields (writer, penciller, genre, publisher, year, summary, reading direction, …) live in the
  archive's `ComicInfo.xml`, read on demand via `ComicSource.metadata()` and written back **whole-file**
  by `MetadataWriter` (temp-then-replace via `ArchiveWriteBack`).
- **The overlay-preserve rule** (`data/metadata/write/MetadataApplier.kt` and
  `MetadataEditViewModel.save`): `ComicInfoWriter` omits nulls and the writer replaces `ComicInfo.xml`
  wholesale, so **a fetched value wins; otherwise the file keeps what it had** (`series.author ?:
  existing?.writer`). Anything left null is *deleted from the user's file*. This overlay is exactly
  where per-field locks hook in.
- **Auto-fetch is series-level.** `SeriesMetadata` (`model/SeriesMetadata.kt`) carries author, artist,
  genres, summary, year, status, readingDirection; volume/count are per-comic. The batch write path
  is `MetadataMatchViewModel` → `MetadataWritePlan` → `MetadataWriteWorker` → `MetadataApplier`.
- **Room is at version 3** (`data/local/YattaDatabase.kt`; migrations in `data/local/Migrations.kt`:
  `1→2` series metadata columns, `2→3` `reading_mode_pinned`). New work takes **`3 → 4`**.
- **The editor VM pattern:** `MetadataEditViewModel` is `@AssistedInject` on `comicId`, lives in a
  `rememberScopedViewModelStoreOwner`-scoped store (`ui/designsystem/ScopedViewModelStoreOwner.kt`),
  loads via `ComicSource`, saves via `MetadataWriter`, then reconciles Room + enqueues a rescan.
- **The action model:** `CoverAction` / `CoverActionItem` / `seriesCoverActions` / `comicCoverActions`
  (`ui/library/CoverActions.kt`) — pure. `comicCoverActions` = MarkRead, MarkUnread, SetAsSeriesCover,
  Convert (if convertible), EditMetadata.

---

## 3. Decisions (locked)

These affect the Room schema and a long-lived UI contract, so they are pinned here rather than
discovered mid-build (per CLAUDE.md "When to Stop and Ask").

### D1 — Modal material: **in-window glass with live blur** (mainline); flat fill is the fallback
Modals render **in-window** through `GlassModalHost` (§4a) and carry real Haze blur of the screen
behind them — the reader's proven recipe, generalized.

**Why in-window at all:** Compose `ModalBottomSheet` / `AlertDialog` render in a **separate platform
window**, and Haze blurs only within one composition (a `hazeSource`/`hazeEffect` pair in the *same*
window). So a platform sheet physically cannot sample the app behind it — the web artifact's
`backdrop-filter` has no cross-window Android equivalent. Rendering the sheet as an in-window overlay
(scrim + sheet inside the screen's own composition) is the only way to get real blur, and it's the
same pattern the reader chrome already ships.

**Why mainline, not a later upgrade:** the combined sheet is a bespoke, near-full-height surface
anyway (it owns its header/insets today), and the two hard parts — live blur and the dismiss gestures
— already exist in this app. Building the host once is *less* total work than shipping every modal on
a platform sheet and then re-hosting the combined sheet later. The cost we accept is owning the
plumbing `ModalBottomSheet` gave for free (scrim, drag, predictive back, IME insets, focus/TalkBack
inertness) — see the risk in §8.

**The flat fallback stays.** `GlassSheet` / `GlassDialog` fall back to the flat `GlassFlatColor` fill
(the `floatingGlassSurface(hazeState = null, …)` path) when there is no meaningful source or a surface
isn't migrated yet — same border/shadow, no live blur — so nothing regresses mid-migration.

### D2 — The combined sheet is a **comic** object sheet
"View · act · edit" is coherent for **one comic** (one `ComicInfo.xml`). It replaces the
series-detail volume long-press (`CoverActionsSheet` on a comic) **and** the standalone editor
(`MetadataEditSheet`).

**Series** long-press on the library grid stays an **action** sheet (mark series read/unread, "Match
metadata…" → the existing match flow) — a series has no single `ComicInfo.xml` to edit inline; bulk
metadata is the match path. Both sheets share the glass container and header; only the comic one
gains view/edit.

### D3 — Per-field locks live in **Room**, keyed by comic
A lock is policy, not comic content, and must not pollute the standard `ComicInfo.xml` (other readers
wouldn't understand it; folder comics have none). Store a serialized field-set on the comic row:

- `comics.locked_fields TEXT NOT NULL DEFAULT ''` — comma-joined `MetadataField` names (e.g.
  `"Writer,Genre"`). Empty = nothing locked. Small, additive, one column.

The incremental scan **must preserve** `locked_fields` on re-upsert (it's not derived from the file).

### D4 — The fetched snapshot lives on the **series**, as JSON
Reset-to-fetched needs "what the last MangaDex fetch returned." Fetch is series-level, and
`SeriesMetadata` is already `@Serializable`:

- `series.fetched_json TEXT` (nullable) — the serialized `SeriesMetadata` from the last confirmed
  match. `MetadataWriteWorker.reconcileSeriesMetadata` writes it; the sheet reads it to offer
  reset-to-fetched per field. Null (never fetched) ⇒ no reset affordance, exactly like the prototype.

### D5 — Locks intervene in the **auto-fetch overlay**, not the manual save
A locked field means "auto-fetch may not overwrite it." So the hook is `MetadataApplier` and the
manual save's equivalent overlay: for a locked field, **always take `existing`, never the fetched
value**. The manual editor writes what the user typed (locks don't gate the user's own edits).

### D6 — Motion: staggered field morph + title FLIP, degrade to fades
View↔edit is not a hard swap. Content leaves as a block and returns **field-by-field** (staggered),
and the **title** does a real FLIP between the display headline and the Title input (the one element
that shares identity across modes). All of it collapses to a fast fade under `LocalReducedMotion`
(rule 6). No per-field cross-DOM FLIP beyond the title — the other fields have no 1:1 destination.

### D7 — Dirty-state Save
Save is disabled until the form (values + locks + direction) differs from the snapshot taken when
edit began; edited fields carry a marker. No accidental no-op write-backs (each one rewrites the
archive and triggers a rescan).

### D8 — Disposition of the other modals
| Modal | Disposition |
|---|---|
| `YattaBottomSheet` / `YattaActionSheet` | Show through `GlassModalHost` (D1/§4a). Everything below inherits it. |
| `YattaDialog` | Glass material; floating (inset, all-corners) short plinth. |
| `PageActionsSheet` | Stays an action sheet, now glass. Gains "Comic info…" → opens the combined sheet for the current comic. |
| `ManageLibrariesSheet` | Stays, now glass; its confirm `YattaDialog` becomes the glass plinth. |
| `MetadataMatchSheetContent` | Stays (the series/bulk path), now glass. Reachable from the series action sheet's "Match metadata…". |
| `MetadataEditSheet` / `MetadataEditSheetContent` | **Retired** — folded into the combined comic sheet. |

---

## 4. Architecture

### 4a. The glass modal host (Stage 0)

One in-window overlay so every modal shares the reader's live-glass recipe instead of a separate
dialog window.

```
ui/designsystem/
├── GlassModalHost.kt        # overlay layer at the nav scaffold; owns scrim + hazeEffect + back + insets
├── GlassModalController.kt  # remembered state: the open sheet/dialog stack; show()/dismiss()
├── GlassSheet.kt            # bottom-sheet shell (drag-dismiss, IME insets, header/footer slots)
└── GlassDialog.kt           # short floating plinth (glass) — replaces YattaDialog's window dialog
```

- **Placement:** at the adaptive scaffold (`ui/navigation/`), wrapping the current destination. The
  destination is tagged `Modifier.hazeSource(state)`; the host draws the scrim + the sheet with
  `Modifier.hazeEffect(state, glassStyle)` — the same source/effect pair the reader chrome uses over
  the live page, now over app content.
- **What the host owns** (that `ModalBottomSheet` gave for free): scrim + tap-to-dismiss; one
  `PredictiveBackHandler`; **drag-to-dismiss** (reuse the reader-gestures detector);
  `WindowInsets.ime` padding so the edit form rides above the keyboard; `semantics` **inertness** on
  the content behind (TalkBack must not wander into it); and resize/rotation survival (Phase 4).
- **Fallback:** `GlassSheet` / `GlassDialog` fall back to the flat `GlassFlatColor` fill when there's
  no source or a caller isn't migrated — nothing regresses mid-migration (D1).
- `YattaBottomSheet` / `YattaActionSheet` / `YattaDialog` become thin wrappers that show through the
  host (or are replaced by `GlassSheet` / `GlassDialog`), so every existing caller inherits it.

### 4b. The combined comic sheet (Stages 1–5)

```
ui/comic/                              # new package (→ :feature:comic later)
├── ComicSheet.kt                      # entry: scoped VM + ComicSheetContent, shown via GlassModalController
├── ComicSheetContent.kt              # testable; view/edit modes, header, actions, fields
├── ComicSheetViewModel.kt            # assisted on comicId (evolves MetadataEditViewModel)
└── ComicSheetState.kt                # UiState (View/Edit), events, mode, dirty, locks, fetched
```

- **Container:** shown as a `GlassSheet` through the host — near-full height, scrolling body, sticky
  header + action row, on live glass with the cover-seed top-edge light-leak. Built on the host from
  the start; never on a platform sheet.
- **VM:** evolve `MetadataEditViewModel` → `ComicSheetViewModel`. It already loads `ComicSource`
  metadata + saves via `MetadataWriter` + reconciles Room. Add: `mode` (View/Edit), the comic's
  `locked_fields` and series `fetched_json`, `isDirty`, and the **actions** (mark read/unread via
  `LibraryRepository`; convert via `ConvertComicWorker`; set-as-series-cover). **Share** stays a UI
  callback (FileProvider is a platform concern, as in `PageActionsSheet`).
- **Locks store:** new `ComicDao` reads/writes `locked_fields`; the VM parses it to a
  `Set<MetadataField>` and back.
- **Fetched store:** `SeriesDao` exposes `fetched_json`; the VM deserializes `SeriesMetadata` and maps
  each `MetadataField` to its fetched value for the reset affordance + the "overridden" marker.

---

## 5. Schema & migration (`MIGRATION_3_4`)

```kotlin
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE comics ADD COLUMN locked_fields TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE series ADD COLUMN fetched_json TEXT")
    }
}
```

- Bump `YattaDatabase` `version = 4`, register `MIGRATION_3_4` where the DB is built (Hilt module),
  and update the exported schema JSON (`exportSchema = true`).
- **Scan preservation:** audit `ComicDao` upsert / `LibraryScanWorker` reconciliation so a rescan
  updates content columns **without** clobbering `locked_fields` (use a targeted update, or read-merge
  the existing row's locks). Add a test that a rescan preserves locks.

---

## 6. Build stages (build + verify after each — CLAUDE.md)

Each stage is independently shippable and leaves the app green (`assembleDebug`, `test`, ktlint).

### Stage 0 — `GlassModalHost` *(in-window, real blur — the mainline)*
- Build the host + `GlassSheet` / `GlassDialog` primitive (§4a): the `hazeSource`/`hazeEffect` pair
  wired at the adaptive scaffold, scrim + tap-to-dismiss, `PredictiveBackHandler`, drag-to-dismiss
  (reuse the reader-gestures detector), `WindowInsets.ime` padding, and `semantics` inertness on the
  content behind.
- `GlassModalController` (remembered) owns the open sheet/dialog; point `YattaBottomSheet` /
  `YattaActionSheet` / `YattaDialog` at it (or replace with `GlassSheet` / `GlassDialog`).
- `SheetAction` / `ListItem` content colors → glass content colors (`GlassContentColor`, muted-white)
  so rows read on the translucent fill; flat `GlassFlatColor` stays as the source-less fallback.
- No behavior change beyond the material. **Verify on device** (IME, predictive back, rotation) — the
  gate this stage doesn't pass without — then **ship.**

### Stage 1 — Combined sheet, **view mode**
- New `ui/comic/` package. `ComicSheetContent` view mode = editorial detail card: cover-seed header
  (eyebrow = series, Bricolage title, `CBZ · N pages`), summary prose, genre/publisher·year/direction
  chips, a credits grid, the file-facts strip, and the `comicCoverActions` rows.
- `ComicSheetViewModel` (from `MetadataEditViewModel`) loads metadata; add read/unread/convert/
  set-cover actions. Show it as a `GlassSheet` via `GlassModalController` (Stage 0), wired into
  series-detail volume long-press **in place of** `CoverActionsSheet` (comic case) and
  `MetadataEditSheet`.
- Spinner → structural **skeleton** on load (§6).

### Stage 2 — **Edit mode** (global toggle) + dirty-state
- Global "Edit" toggle flips the sheet: fields become `YattaField`s (reuse `MetadataFieldSections`
  layout — Identity / Credits & details / Reading segmented control), actions swap for Cancel / Save.
- Snapshot on entering edit; `isDirty` in state; Save disabled while clean; edited-field markers.
- Save path unchanged (writes form via `MetadataWriter`, respecting the modeled-blank-means-delete /
  unmodeled-null-preserves rule already in `MetadataEditViewModel.save`).

### Stage 3 — Per-field **locks** (schema `3→4`)
- `MIGRATION_3_4` + `version = 4` + schema export (§5).
- `ComicSheetViewModel` loads/saves `locked_fields`; edit mode shows a per-field lock toggle (seed
  when locked), persisted on Save.
- **Fetch-respects-locks:** thread the comic's locked set into the overlay —
  `MetadataWriteItem` gains `lockedFields: Set<MetadataField>` (read from Room in `MetadataWriteWorker`),
  and `MetadataApplier.buildComicMetadata` takes locks: a locked field keeps `existing`, never the
  fetched value. Pure → unit-test each field's lock/overlay outcome.

### Stage 4 — **Reset-to-fetched** (schema already at 4)
- `series.fetched_json` written by `MetadataWriteWorker.reconcileSeriesMetadata` on a confirmed match.
- `ComicSheetViewModel` maps `fetched_json` → per-field fetched values; edit mode shows the ↺ reset
  button when a field diverges from fetched, restoring it on tap. A field != fetched is the
  "overridden" marker.

### Stage 5 — Motion (D6)
- Staggered field morph on view↔edit; the title FLIP between headline and Title input; both degrade
  to fades under `LocalReducedMotion`. Reuse `Motion.spatial` / `Motion.effects`.
- Optional: cover shared-element flight into the sheet header (`comic-cover-$hash`, via
  `Modifier.coverSharedElement`) — only if it composes cleanly from every entry point; keyless
  fade-through otherwise (motion rule: no key where two live sources could hold it).

### Stage 6 — Route the remaining modals through the host (D8)
- With the host live since Stage 0, the incidental modals are the **easy** (no-text-input) in-window
  cases: `PageActionsSheet` (gains "Comic info…" → the combined sheet), `ManageLibrariesSheet` + its
  confirm dialog, and `MetadataMatchSheetContent` (reachable from the **series** action sheet's "Match
  metadata…") all render via `GlassSheet` / `GlassDialog`.
- Delete `MetadataEditSheet` / `MetadataEditSheetContent` and their route/wiring once the comic sheet
  covers every caller.

---

## 7. Testing

- **Migration:** `MigrationTest` `3→4` (columns added, defaults correct, existing rows intact).
- **Scan preserves locks:** a rescan of a comic with `locked_fields` keeps them (regression for §5).
- **Lock-aware overlay (pure):** `MetadataApplier.buildComicMetadata` with locks — a locked `Writer`
  keeps `existing.writer` even when `series.author` is present; an unlocked one takes the fetched
  value; unmodeled fields still survive (the existing data-loss guard).
- **Dirty state / lock set / fetched-diff (pure):** small selectors (`isDirty`, `overriddenFields`,
  `MetadataField ↔ locked_fields` (de)serialize) tested without Android.
- **Testable composable:** `ComicSheetContent(state, onEvent)` renders both modes from a fake state
  (the `FooScreen`/`FooScreenContent` pattern). Because the sheet is now an in-window composable (not
  a platform `ModalBottomSheet`), the content renders in a `@Preview` directly.
- **Host is instrumented, not unit-testable:** IME insets, focus/TalkBack inertness, predictive back,
  drag-dismiss, and rotation/resize are on-device / instrumented behavior. Unit-test only the pure
  `GlassModalController` state machine (show/dismiss/stack); everything else is **device verification**
  (see §8).
- Keep color/lock math **pure Kotlin** — `isReturnDefaultValues = true` in this module makes
  `android.graphics`/`ColorUtils` return 0 in unit tests (see [[unified-controls-design]]).

---

## 8. Risks & open questions

- **In-window plumbing is the real work (D1), not the blur.** The host must own IME insets (the edit
  form rides above the keyboard), focus/TalkBack **inertness** of the content behind, drag +
  predictive-back dismiss, and **rotation/resize survival** — which lands right on Phase 4 (window
  adaptivity). The blur itself is the reader's proven recipe. All of this needs **on-device
  verification** (no emulator in the implementing sessions — several past features are still
  device-unverified), so **Stage 0 is not "done" until the keyboard + rotation behavior is checked on
  the tablet.** The flat-glass fallback keeps un-migrated / source-less surfaces safe in the meantime.
- **One host, many entry points.** Modals open from SeriesDetail, Library, and the Reader — each host
  screen needs the `hazeSource` tag. Centralizing the host at the adaptive scaffold means wiring that
  once, but confirm every modal-opening screen actually routes through that scaffold.
- **Whole-file `ComicInfo.xml` replace stays the write model.** The overlay-preserve rule is what
  keeps it safe; locks extend it. **Do not** let the combined sheet write a field the form doesn't
  model as null.
- **Fetched snapshot is series-level.** Reset-to-fetched is meaningful for series fields (author,
  genre, summary, year, direction). Per-comic volume/count aren't in the reset scope for v1 — call it
  out in UI copy if needed.
- **Locks are per-comic; fetch is per-series.** A user locking `Writer` on one volume doesn't lock the
  siblings. That's the correct granularity (each file is edited independently) but worth confirming;
  a "lock across series" bulk action is a possible follow-up.
- **Folder comics** have no in-archive `ComicInfo.xml` — the writer emits a sibling file; verify the
  combined sheet + locks behave for `FORMAT_FOLDER`.
- **Reader entry point.** "Comic info…" from `PageActionsSheet` needs the reader to resolve the
  current comic's id; confirm the reader has it to hand.

## 9. Out of scope / follow-ups

- Bulk "lock across series" and a series-level fetched snapshot diff.
- Bookmarks (still stubbed in `PageActionsSheet`).
- Extracting `ui/comic/` into a `:feature:comic` Gradle module (mirrors the deferred multi-module
  split).