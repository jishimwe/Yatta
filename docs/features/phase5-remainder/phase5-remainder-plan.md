---
type: plan
feature: phase5-remainder
status: in-progress
tags:
  - type/plan
  - status/in-progress
  - feature/phase5-remainder
---

# Phase 5 Remainder — Plan

> **Progress.** §4 (**5b — page filters**, including auto-crop) **shipped 2026-08-05** — see
> [[page-filters-design]]. Everything from §5 onward (5c, 5d, 5e) is unstarted. **`MIGRATION_6_7` was
> claimed out of band by [[settings-metadata-consent-fix-plan]] (#61)**, landing `comics.volume`,
> `.summary`, `.writer`, `.penciller`, `.genre`, `.publisher`, `.metadata_year`,
> `.metadata_reading_direction` and `.metadata_pending_writeback` — three of those names
> (`writer`/`penciller`/`genre`) are exactly what 5c-A below already planned to add, for a compatible
> reason (both want "the last known value of this `ComicInfo.xml` field," fed from different write
> paths). Every migration number below is renumbered up by one accordingly: the next migration to be
> written is now `MIGRATION_7_8` for 5c-A, and it no longer needs its own `ALTER TABLE` for those three
> columns — see §5.1.

The rest of Phase 5: **5b** page filters, **5c** library power, **5d** reader power, and the
optional **5e** S Pen annotation. 5a ([[archive-formats-plan]]) and the metadata-fetch carve-out
([[metadata-fetch-plan]]) already shipped, as did the multi-root slice of 5c
([[polish-12-multiple-library-roots-plan]]).

This document **supersedes** [[page-filters-plan]], [[library-power-plan]], [[reader-power-plan]]
and [[spen-annotation-plan]] wherever they disagree. Those four were written between 27 Jun and
5 Jul 2026; the codebase has moved a long way since (Room is at **v7**, not v2; the search bar,
cover rail, Material modals and metadata edit screen they reference are all retired). §1 is the
audit of that drift — read it before trusting anything in the older docs.

---

## Task board

<!-- Tracked by docs/tools/track.py: check a box in the commit that lands the work.
     The sections below stay authoritative for HOW; this board is the state. -->

- [x] 5a — archive formats (CBR/CB7/CBT) — see [[archive-formats-design]]
- [x] 5b — page filters + auto-crop — see [[page-filters-design]]
- [x] 5c multi-root slice — see [[polish-12-multiple-library-roots-design]]
- [ ] 5c-A — Search: `comics_fts` FTS4 (credits columns already landed via #61), `MIGRATION_7_8`
- [ ] 5c-B — Collections
- [ ] 5c-C — Tags
- [ ] 5c-D — Backup/restore (**blocked on** [[comic-identity-plan]])
- [ ] 5d — Reader power (bookmarks, volume-key paging, incognito, app lock)
- [ ] 5e — S Pen annotation (optional)

## Context

### Why one umbrella doc

The four sub-plans were split so each could ship independently, and that still holds — the
sequencing in §3 keeps every slice independently shippable. But they share one Room schema, one
settings surface, one modal grammar and one scan worker, and each was written against a snapshot
of the app that no longer exists. Re-baselining them four times separately would repeat the same
audit four times and risk four different answers to the same question (which migration number,
which sheet family, where per-series preferences live).

### What already shipped from these plans

| Sub-plan | Already done | Where |
|---|---|---|
| 5c multiple watched roots | ✅ | [[polish-12-multiple-library-roots-design]] |
| 5c "Remove root" action | ✅ | `ManageLibrariesSheet` |
| 5d metadata editor + MangaDex fetch | ✅ | [[metadata-fetch-design]], later reworked into `ComicSheet` edit mode ([[unified-modals-design]]) |
| 5d per-comic direction pinning | ✅ (partial — see §6.2) | [[reader-direction-resolution-design]] |
| 5e kotlinx-serialization dependency | ✅ already in the catalog | `gradle/libs.versions.toml` |

---

## 1. Re-baseline — where the four sub-plans are wrong

Every row below was verified against the working tree at `93bd861` (2026-08-03).

| # | Sub-plan says | Reality | Consequence |
|---|---|---|---|
| D1 | Room at **v2**; 5c takes `v2→v3`, 5d `v3→v4`, 5e `v4→v5` | Room is at **v7** (`YattaDatabase.version = 7`, schemas `1..7.json`, `MIGRATION_1_2`…`MIGRATION_6_7`) — `MIGRATION_6_7` was claimed by #61, not 5c-A | Renumber, and split: 5c is four units taking `7→8`/`8→9`/`9→10`, 5d takes `10→11`, 5e `11→12`. See §3. |
| D2 | FTS5 via an `@Fts5` annotation | **Room has no `@Fts5`.** `room-common-jvm-2.8.4.jar` exposes `Fts3`, `Fts4`, `FtsOptions` only | Use `@Fts4`. A hand-rolled FTS5 table would fail Room's compile-time query verification unless every query became `@RawQuery`. §5.3. |
| D3 | FTS indexes `comics(series_name, title, writer, penciller, summary)` as an **external-content** table | `ComicEntity` **now has** `writer`/`penciller`/`genre` columns (#61, `MIGRATION_6_7`), but `summary` still lives on both `series` **and**, as of #61, `comics` (a different summary — the comic sheet's manual per-comic edit, not the series-level MangaDex one) | External content is still impossible (columns must exist on the content table, and can't span two tables) — use a **standalone** FTS4 table as planned, just skip the now-redundant `ALTER TABLE` for the credits columns. §5.1–5.3. |
| D4 | "`<Genre>` / `<Tags>` from `ComicInfo.xml` are already parsed on import" | `ComicInfoParser` parses them into `ComicMetadata`, but `LibraryScanWorker` never persists them — and its fast path doesn't even open the source | Tags-from-genre needs new columns *and* a scan change *and* a heal path. §5.2. |
| D5 | `DockedSearchBar` wired to an in-memory filter | Retired in polish-14. Search is `FloatingGlassSearchField` → `LibraryViewModel.onSearchQueryChanged` → `LibraryRepository.searchAllSeries` → `SeriesDao.searchAllSeriesWithStats` (`name_key LIKE '%q%'`) | Search is already DB-backed and **series**-scoped. FTS replaces the `LIKE`, and must map comic hits back up to series to keep the grid contract. §5.3. |
| D6 | Collections rail "reuses `CoverRail`" | `CoverRail` was deleted in polish-10 | Rails are now a `LazyRow` of `CoverCard` inline in `LibraryScreenContent`/`LibraryGrid`. §5.9. |
| D7 | Filter sheet / bookmark sheet are `ModalBottomSheet` | Material modals retired in unified-modals; every sheet is `GlassSheet`/`YattaActionSheet` under a `GlassModalHost`, and belongs to one of **two families** (design-language §6) | New modals must pick a family. Filter / series-settings / library-filter / collection-picker are **task panels** (`TaskPanelHeader`); bookmarks-on-a-page is an **object sheet** row. §4.4, §5.6, §5.10, §6.1. |
| D8 | `ComicSettingsStore` (DataStore) is "the model" for new stores | It is Room-backed (`RoomComicSettingsStore` over `read_progress`); DataStore is only the legacy fallback. The current DataStore idiom is `AppSettingsStore` — a **constructor-injected** `DataStore<Preferences>` (polish-19 chose this for testability) | New stores copy `AppSettingsStore` + `AppSettingsModule`, and need a `@Qualifier` because `AppSettingsModule` provides an **unqualified** `DataStore<Preferences>`. §4.1, §5.6. |
| D9 | 5c owns `SeriesEntity.reading_mode_override` / `fit_mode_override` | The same plan then decides DataStore is the single source of truth for live per-series reading prefs | Those two columns would be dead on arrival. **Dropped** from the migration. §5.5. |
| D10 | Filters apply via `Modifier.graphicsLayer { colorFilter = … }` | `SubSamplingImage` takes a **first-class `colorFilter: ColorFilter?` parameter**, applied per tile in `drawImageTile` (telephoto 0.19.0 sources, verified). Meanwhile `GraphicsLayerScope.colorFilter`'s own KDoc says: *"Setting of this to any non-null will force this GraphicsLayer to use an offscreen compositing layer for rendering"* | The old route would offscreen-composite a full 2560×1600 page for something as cheap as grayscale. Telephoto's parameter is strictly better. Only the blur/sharpen half needs `graphicsLayer`. §4.2. |
| D11 | Auto-crop applies "via telephoto `alignment` + content inset" | There is **no crop API** on `SubSamplingImage` or `SubSamplingImageSource`. `ZoomableState` exposes `contentScale`/`contentAlignment` (both interfaces) and `setContentLocation`, none of which crop | Auto-crop is a spike with a hard cut line, not a task. §4.5. |
| D12 | Volume-key intercept is gated on `navController.currentDestination` | The reader is **not** a nav destination — it is an `AnimatedContent` overlay above the still-composed library/series screen (`YattaNavHost`, `activeReaderInput`) | That guard would never be true. Needs a `ReaderPresence` singleton set by `ReaderScreen`. §6.3. |
| D13 | Volume keys need new key plumbing | `ReaderKeyAction`, `keyToReaderAction`, and `handlePagedKeyAction`/`handleWebtoonKeyAction`/`handleContinuousHorizontalKeyAction` **all exist** (Pillar C) | Volume paging is a new *source* for an existing action type, not a new pipeline. Much smaller than specced. §6.3. |
| D14 | `LockViewModel` is `@HiltViewModel` **and** `@Singleton` | A `ViewModel` cannot be a Dagger `@Singleton` — those scopes are mutually exclusive | Becomes a plain `@Singleton class AppLockManager`. §6.5. |
| D15 | 5d bookmark icon goes "in the reader chrome"; `PageActionsSheet` has a Bookmark stub | polish-18 **deleted** the inert `Bookmark` row. The chrome is now floating-glass pieces + a `PageTracker` dock, not a bar | Bookmarks re-enter through the `PageActionsSheet` tray as a *working* row plus a bookmarks task panel. §6.1. |
| D16 | 5e hover targets `PageThumbnailItem` | Extracted to the shared `PageThumbnailGrid` (polish-05) | Retarget. §7. |
| D17 | 5e needs kotlinx-serialization added | Already in `libs.versions.toml` (1.11.0) since metadata-fetch | Dependency table is empty for 5e. §7. |
| D18 | 5c backup restores by copying files back | SAF **persisted URI grants do not survive** onto a fresh install; `LibraryEntity.rootUri` would point at trees the new install cannot read | Restore needs a grant check + a "re-link folder" flow, or the restored library silently fails on every open. §5.13. |
| D19 | Collections key on `series.id` and the plan notes ids "are not stable" | `SeriesDao.upsertSeries` keeps ids stable across rescans, **but** `LibraryRepository.reconcileSeriesMetadata` merges by reassigning comics to a colliding series and leaving the original row empty | A collection can end up pointing at an emptied series row. Cross-refs must be re-pointed in that merge branch. §5.9. |
| D20 | 5d "app lock wrapping `YattaNavHost`" in `MainActivity` | `MainActivity` is 17 lines; the theme root is `ui/YattaApp.kt` | The gate belongs in `YattaApp`, inside the theme, outside the nav host. §6.5. |

---

## 2. Scope

**Included** — the four remaining sub-milestones, re-specced:

- **5b Page filters** — colour-matrix filters, denoise, sharpen; per-comic + global persistence; a
  filter task panel. Auto-crop **spike-gated** (§4.5).
- **5c Library power** — the `v7→v10` schema, persisted credits/genre, FTS4 search, series
  overrides + per-series settings, collections, tags, duplicate detection, backup/restore.
- **5d Reader power** — bookmarks, the per-series reading cascade, volume-key paging, incognito
  reading, and app lock **last and cuttable**.
- **5e S Pen** — annotation canvas, hover preview, region-select zoom. **Sequenced last, skippable**;
  its migration stays out of the shipping schema until it is actually built.

**Excluded:**

- Everything in §13 of the product plan (Play Store publication) — a separate track.
- Phase 7 connectivity (OPDS/SMB/sync).
- Task 10 of Phase 4 (`window-adaptivity-design.md` + the Tab S11 matrix) — still the open
  predecessor, tracked in [[window-adaptivity-plan]], not here.
- De-moiré filtering, filter baking into the extraction cache, cloud backup, cross-app reading-list
  import, OCR, annotation export — all excluded by the original sub-plans and still excluded.

### Locked decisions (2026-08-04)

| # | Decision |
|---|---|
| L1 | **5e is in scope but sequenced last and skippable.** Its Room migration is assigned at ship time and never folded into an earlier one. |
| L2 | **Incognito ships; app lock is specced but sequenced last and cuttable.** Cutting it removes `androidx.biometric` and the `FragmentActivity` question entirely. |
| L3 | **Backup is a ZIP of the DB + DataStore files**, with a manifest and a `backup schema ≤ current app schema` restore policy, **plus** the SAF re-link flow from D18. |
| L4 | **Auto-crop is spike-gated with a hard cut line.** If the spike cannot prove sharp tile decode through a custom `ContentScale`, 5b ships without it and `PageFilterSpec` never gains the field. |

---

## 3. Sequencing & migration ledger

Order is chosen by risk and dependency, not by letter:

```
5b            (no schema)
  → #61 settings-metadata-consent fix   (v6 → v7, shipped out of band)
  → 5c-A Search           (v7 → v8)
  → 5c-B Series identity  (v8 → v9)
  → 5c-C Organisation     (v9 → v10)
  → 5c-D Data safety      (no schema)
  → 5d-1 Bookmarks        (v10 → v11)
  → 5d-2…4                (no schema)
  → [5d-5 app lock]       (no schema)
  → [5e]                  (v11 → v12)
```

- **5b first** — zero schema risk, entirely additive, and it exercises the reader surface while the
  reader is still fresh in context.
- **5c before 5d** — 5d's reading cascade consumes `SeriesSettingsStore`, which 5c-B builds. If the
  order is ever reversed, `SeriesSettingsStore` moves with 5d.
- **Every migration ships with its consumer, never ahead of it.** 5c is four units, not one, and
  each carries only the schema its own code reads. The alternative — one `MIGRATION_7_8` covering
  all of 5c — was considered and rejected: it bets that all four units ship, and if 5c-C is later
  cut or redesigned the app has already shipped `collections`/`tags` with nothing reading them.
  That is the same dead-column failure this plan calls out in D9, and the codebase's own rule is
  that versions are assigned in **ship order**. The cost is two extra `MigrationTest` pairs and two
  extra chain extensions; the benefit is that **any 5c unit can be deferred without leaving a trace
  in the schema** — which matters most for 5c-D, already flagged as the first thing to cut if 5c
  drags.
- **App lock and 5e are tail work** — cutting either changes nothing upstream.

### Migration ledger

| Migration | Owner | Contents |
|---|---|---|
| `MIGRATION_6_7` | settings-metadata-consent fix (#61) — **shipped** | `comics.volume`, `.summary`, `.writer`, `.penciller`, `.genre`, `.publisher`, `.metadata_year`, `.metadata_reading_direction`, `.metadata_pending_writeback` |
| `MIGRATION_7_8` | 5c-A Search | `comics_fts` (FTS4 virtual table) only — the credits columns it originally needed already exist, added above |
| `MIGRATION_8_9` | 5c-B Series identity | `series.sort_name`, `series.custom_color`, `series.custom_cover_uri` |
| `MIGRATION_9_10` | 5c-C Organisation | `collections`; `collection_series_xref`; `tags`; `comic_tag_xref` (+ their indices) |
| — | 5c-D Data safety | none — backup/restore reads the schema, never changes it |
| `MIGRATION_10_11` | 5d-1 Bookmarks | `bookmarks` + `idx_bookmarks_hash` |
| `MIGRATION_11_12` | 5e-1 | `annotations` (isolated; only if 5e is built) |

Numbers assume the order above. If a unit is cut or reordered, **renumber to the next free version at
ship time** — that rule is why these are split in the first place.

Rules that apply to every one of them, no exceptions:

1. Never `fallbackToDestructiveMigration` — explicit `Migration` objects in `data/local/Migrations.kt`,
   registered in `di/DatabaseModule.kt`.
2. Bump `YattaDatabase.version`, run `assembleDebug`, and **commit the exported `app/schemas/N.json`**.
3. `MigrationTest` gets a `migrateNToN+1_*` pair — one "existing rows get the default", one "the new
   column is writable", matching `migrate5To6_*` — **and** the full-chain test renamed and extended
   one step at a time: `migrateAll1To6_preservesData` → `…1To7` (done, #61) → `…1To8` → `…1To9` →
   `…1To10` → `…1To11` → `…1To12`. Six renames across the phase rather than three is the visible cost
   of splitting the migrations, and it is the right price. The chain test is the step most easily forgotten, and it
   is the one that caught `MigrationTest` never having passed at all (see [[test-layer-design]]).
4. For the FTS4 table specifically: Room generates its own `CREATE VIRTUAL TABLE` statement and
   validates the identity hash. Write the migration, build, then diff the exported schema — do not
   hand-guess the `USING fts4(...)` clause.

### Task 0 — mark the superseded plans (do this first)

Add a two-line banner to the top of [[page-filters-plan]], [[library-power-plan]],
[[reader-power-plan]] and [[spen-annotation-plan]]: *superseded by [[phase5-remainder-plan]], see
its §1 for the drift audit*. Leave their bodies intact as history. This is the cheapest possible
guard against a cold session implementing a stale plan; it costs one commit.

---

## 4. 5b — Page filters

> ✅ **Shipped 2026-08-05** (`15b676d`…`1d46296`). The L4 cut line was **not** taken — the auto-crop
> spike passed. [[page-filters-design]] records what was built, including four deviations from this
> section: the entry point (the overflow dropdown this planned to hang "Filters…" off was itself
> deleted in the same session), the sheet's anatomy, `buildRenderEffect`'s signature, and a plain
> map in place of the `LruCache` in §4.5.

**No schema change. No new dependency. No cache impact.**

### 4.1 Model + store

- `model/PageFilterSpec.kt` — `data class PageFilterSpec(grayscale: Boolean, sepia: Boolean,
  brightness: Float, contrast: Float, saturation: Float, denoise: Float, sharpen: Boolean)`, all
  ranges documented, `companion object { val None }` = identity. Plus the **pure**
  `fun PageFilterSpec.toColorFilter(): ColorFilter?` — `androidx.compose.ui.graphics.ColorMatrix` is
  pure Kotlin, so this is JVM-unit-testable with no Robolectric.
- `ui/reader/PageFilterEffects.kt` — the Android-graphics half: `toRenderEffect(size, sharpen)`
  plus the AGSL shader holder. Separate file because `BlurEffect`/`RuntimeShader` need a device or
  Robolectric, and mixing them into `model/` would make the pure tests impure.
- `data/FilterSettingsStore.kt` + `di/FilterSettingsModule.kt` — mirrors `AppSettingsStore` /
  `AppSettingsModule` exactly: a constructor-injected `DataStore<Preferences>` over a
  `filter_settings` file, behind a new `@FilterSettings` qualifier (required — `AppSettingsModule`
  already provides an unqualified `DataStore<Preferences>`, so a second unqualified binding is a
  duplicate-binding compile error). API: `suspend fun load(comicId: String): PageFilterSpec` falling
  through per-comic → global, and `suspend fun save(comicId: String?, spec)` where `null` = global.

**Colour maths, spelled out so the tests are writable.** All five compose into **one** `ColorMatrix`,
applied in this order:

1. **saturation** `s ∈ [-1, 1]` → `setToSaturation(1 + s)`; `-1` is fully desaturated, `0` identity.
2. **grayscale** → `setToSaturation(0f)`, overriding (1) when on.
3. **sepia** → grayscale followed by a warm tint matrix.
4. **contrast** `c ∈ [-1, 1]` → scale `k = 1 + c` on RGB with offset `(1 - k) × 127.5` (pivot about
   mid-grey; `ColorMatrix`'s fifth column is a 0–255 offset).
5. **brightness** `b ∈ [-1, 1]` → offset `b × 255` on RGB.

Compose's `setToSaturation` uses Rec.709 luma weights **0.213 / 0.715 / 0.072** — the tests assert
against those, not the older 0.299/0.587/0.114 set. Identity spec ⇒ `toColorFilter()` returns
`null`, so the unfiltered path is byte-identical to today.

### 4.2 Applying the filters

```kotlin
// PageImageSurface, ReaderPage.kt
SubSamplingImage(
    state = imageState,
    contentDescription = …,
    colorFilter = filterSpec.toColorFilter(),   // per-tile, at draw time — no offscreen buffer
    modifier = modifier
        .then(crossAxisModifier)
        .then(spatialFilterModifier)             // ONLY when a RenderEffect is actually needed
        …
)
```

Two deliberate differences from the old plan:

- **Colour goes through telephoto's own parameter**, not `Modifier.graphicsLayer { colorFilter }`.
  `drawImageTile` passes it straight to each tile's `Painter.draw` — no full-page composite, and it
  survives zoom because it is applied per tile at every scale. This is not a stylistic preference:
  `GraphicsLayerScope.colorFilter` is documented to *"force this GraphicsLayer to use an offscreen
  compositing layer for rendering"*, so the old route would pay a full-page offscreen buffer to
  render grayscale.
- **The `graphicsLayer` is conditional.** An always-attached `graphicsLayer` forces a render node
  even at identity. `spatialFilterModifier` is `Modifier` (nothing) unless `denoise > 0 || sharpen`.

Spatial filters, when on:

- **Denoise** → `BlurEffect(radiusX = denoise × 6f, radiusY = denoise × 6f, edgeTreatment =
  TileMode.Clamp)` — note Compose's `TileMode.Clamp`, and that `radiusY` defaults to `radiusX` so
  one argument suffices.
- **Sharpen** → a compile-once AGSL `RuntimeShader` (Laplacian unsharp mask) wrapped via
  `android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()`,
  chained after denoise with `createChainEffect` when both are on. The shader is held in a
  `@Singleton` so the ~50 ms AGSL compile happens once at injection, never in a draw pass. Its
  `size` uniform is set from `GraphicsLayerScope.size` inside the `graphicsLayer` block, so a window
  resize re-uniforms without rebuilding the shader.

**Perf risk, to be measured on device (§10.4):** a `RenderEffect` on a full-bleed page forces an
offscreen buffer at viewport resolution — ~2560×1600 on the Tab S11. If paging stutters with
denoise or sharpen on, the fallback is to gate spatial filters to non-scrolling states (apply on
settle, drop during fling). Colour-matrix filters carry no such risk.

### 4.3 ViewModel wiring

- `ReaderUiState.Loaded` gains `filterSpec: PageFilterSpec = PageFilterSpec.None`.
- `ReaderEvent` gains `SetFilter(spec)` and `ResetFilter`.
- `ReaderViewModel.open()` loads the spec (per-comic → global) alongside the existing settings load.
- **Persistence is debounced.** Sliders emit continuously; writing DataStore per frame would be a
  write storm. State updates immediately; a `MutableStateFlow<PageFilterSpec>` collected in `init`
  with `debounce(400)` does the persisting. This is a real behavioural requirement, not a nicety.

### 4.4 Filter sheet

A **task panel** (design-language §6), built on **`YattaActionSheet(title = …)`** — the same
primitive `SettingsSheet` and `ManageLibrariesSheet` already use, which composes `TaskPanelHeader`,
the ✕, the divider and the insets over `GlassSheet` for free. Do **not** reach for raw `GlassSheet`;
that is reserved for a sheet owning its own header (the near-full-height comic form). Contents:
sliders for brightness/contrast/saturation/denoise, toggle rows for grayscale/sepia/sharpen, and a
`YattaTonalButton` reset. No `SheetTray`, no seeded primary — those belong to object sheets.

Entry point: a **"Filters…" row in the existing `ReaderTopBar` overflow `DropdownMenu`**, directly
mirroring the "Page actions…" row already there, opened through `requireGlassModalController()`.
Chosen over a new floating-glass glyph because the top bar's right cluster already carries a
direction pill and an overflow circle, and a fourth floating piece crowds it. If the sheet proves
worth promoting after device use, a dedicated glyph is a one-line follow-up.

### 4.5 Auto-crop — spike, with a cut line (L4)

**The problem.** Neither `SubSamplingImage` nor `SubSamplingImageSource` exposes a crop region, and
`ZoomableState` offers only `contentScale`, `contentAlignment` and `setContentLocation`. The obvious
workaround — wrapping the page in `Modifier.graphicsLayer { scaleX = 1/cropW; … }` — magnifies
tiles telephoto has *already decoded at the un-cropped scale*, which is exactly the
nearest-neighbour-style upscale CLAUDE.md forbids.

**The spike (timeboxed, one sitting).** `ContentScale` and `Alignment` are both interfaces. Build a
`CroppedContentScale(base, bounds)` that reports the scale factor needed for the crop box to fill
the viewport, paired with a `CropAlignment(bounds)` that offsets to the crop box's centre. Because
telephoto derives its `baseZoomFactor` — and therefore its tile sampling level — from
`contentScale`, tiles should decode *at the cropped resolution*, which is the whole point.

**Acceptance:** with a 0.8 × 0.9 crop applied, the page reaches
`isImageDisplayedInFullQuality` (telephoto publishes this through its semantics, so it is
assertable, not just eyeballable) and pinch-zoom coordinates still land correctly.

**Cut line:** if the spike fails, 5b ships colour + denoise + sharpen, `PageFilterSpec` never gains
`autoCrop`, and auto-crop becomes its own follow-up plan. Do **not** ship the `graphicsLayer`
fallback — a blurry page is a worse product than no auto-crop.

If the spike passes, the analyser is `reader/decode/CropBoundsAnalyzer.kt` with a deliberately pure
seam — `analyze(pixels: IntArray, width: Int, height: Int): CropBounds` — so the JVM test needs no
`Bitmap`. Threshold: luminance > 0.98 = white margin, < 0.02 = black margin. Results cache in an
in-memory `LruCache<String, CropBounds>` keyed `"$comicId:$pageIndex"`, never persisted.

### 4.6 Tasks

1. `PageFilterSpec` + `toColorFilter()`; unit tests for the matrix maths. `assembleDebug`, `test`.
2. `FilterSettingsStore` + `@FilterSettings` qualifier + module; round-trip test. `assembleDebug`.
3. Wire `colorFilter` into `PageImageSurface`; verify grayscale renders and no cache eviction occurs.
4. `PageFilterEffects.kt` — `BlurEffect` + AGSL sharpen singleton + conditional `graphicsLayer`.
5. VM: `filterSpec` in state, `SetFilter`/`ResetFilter`, debounced persistence; Turbine tests.
6. `FilterSheet` task panel + the overflow entry point; Roborazzi preview.
7. **Spike** (§4.5) → auto-crop, or record the cut in the design doc.
8. Gate: `ktlintFormat` → `ktlintCheck` → `assembleDebug` → `test` → `verifyRoborazzi`.

---

## 5. 5c — Library power

The largest sub-milestone by a wide margin — so it is **four independently shippable units**, each
carrying its own migration alongside the code that reads it. Any unit can be deferred without
stranding schema.

| Unit | Ships | Migration |
|---|---|---|
| **5c-A Search** | scan persistence, FTS4 search (credits columns already shipped, #61) | `7 → 8` |
| **5c-B Series identity** | series overrides + per-series settings | `8 → 9` |
| **5c-C Organisation** | collections, tags, filter panel, duplicates | `9 → 10` |
| **5c-D Data safety** | backup & restore | none |

---

## 5c-A — Search

### 5.1 `MIGRATION_7_8`

`comics.writer`/`penciller`/`genre` **already exist** — added by `MIGRATION_6_7`
([[settings-metadata-consent-fix-plan]], #61), which claimed this migration slot first and reused
these exact three column names for a compatible purpose (the comic sheet's manual edit persistence).
Nothing here needs to `ALTER TABLE` for them; this migration is the FTS table alone:

```sql
-- comics_fts: exact CREATE statement comes from Room's exported 8.json, not from here
```

`genre` living on `comics` (not with 5c-C's tags) is still deliberate, just no longer this migration's
own decision to make — it's a plain `ComicInfo.xml` field the scan can read in the same pass as
`writer`/`penciller` once §5.2 below wires that up, and it stays inert until 5c-C reads it — an unused
*column on an existing table* fed by an existing parser, not an unused *table*, which is the
distinction D9 actually cares about.

### 5.2 Scan persists credits + genre

`LibraryScanWorker.collectMetadata` currently discards `ComicMetadata.writer/penciller/genre`.

- **Slow path** (source opened): pass them through `ScannedComic` into
  `LibraryRepository.upsertComic` → `ComicDao.upsertComic`, with `?: existing` semantics matching
  how `year`/`edition` already merge.
- **Fast path** (content signature unchanged, source never opened): carry existing values forward.
  Unlike `year`/`edition` these **cannot be re-derived from the filename**, so there is no heal —
  they populate on the first scan after a file actually changes, or on a forced full rescan. Say so
  in the code comment; an over-promised heal is worse than a documented gap.
- One-time backfill: the "Rescan" action already exists per root in `ManageLibrariesSheet`. Populating
  credits for an existing 329-row library therefore needs a *content* change or a deliberate
  full re-import. Note this in the design doc as a known limitation rather than inventing a
  migration-time backfill that cannot read archives.

### 5.3 FTS4 search

- `ComicFtsEntity` — a **standalone** (not `contentEntity`) `@Fts4` entity: `@PrimaryKey
  @ColumnInfo(name = "rowid") comicId: Long`, plus `seriesName`, `title`, `writer`, `penciller`,
  `summary`. Standalone specifically because `summary` — still — can't be a straight `contentEntity`
  column reference: external content requires every indexed column on one table, and as of #61 there
  are *two* summaries (`series.summary`, MangaDex-fetched, and `comics.summary`, the comic sheet's
  manual per-comic edit). Pick one deliberately here (recommend `comics.summary` first with a
  `series.summary` fallback, mirroring how `buildForm`'s own merge already prefers the more specific
  value) rather than defaulting to whichever the original single-table plan assumed. The duplication
  into the FTS row is a few KB of text either way.
  Room's contract, quoted: *"If the entity has a `@PrimaryKey`, it must be named `rowid` and must be
  of `INTEGER` affinity"*, and **every other field is `TEXT` affinity**. That second half rules out
  carrying a `libraryId: Long` on the FTS row — see the delete scope below.
- **Population**: `ComicFtsDao.replaceForLibrary(libraryId, rows)` — delete + insert, called at the
  end of `LibraryScanWorker` **and** at the end of `MetadataWriteWorker`. The second call matters:
  without it a freshly MangaDex-matched series is not searchable until the next scan, which is the
  kind of gap that reads as a bug. Because the FTS row cannot hold a numeric `libraryId`, the delete
  scopes through the real tables —
  `DELETE FROM comics_fts WHERE rowid IN (SELECT c.id FROM comics c JOIN series s ON c.series_id =
  s.id WHERE s.library_id = :libraryId)` — and the insert rows are built from that same
  `comics ⋈ series` join, which is also where `summary` comes from.
- **Query sanitisation is mandatory.** FTS `MATCH` raises `SQLiteException` on bare punctuation and
  unbalanced quotes — a user typing `"` into the search field would crash the query. Add a pure,
  unit-tested `ftsQuery(raw: String): String?` that strips non-alphanumerics, splits on whitespace,
  appends `*` to the final token for prefix matching, and returns `null` when nothing survives.
  `null` ⇒ fall back to the existing `LIKE` path, which also keeps single-character queries working.
- **Result shape stays series-scoped** (D5): FTS returns comic rowids → distinct `series_id` → a new
  `SeriesDao.getSeriesWithStatsByIds(ids)` reusing the existing `SeriesWithStats` projection. The
  grid, the hero selectors and the match-count text are all unchanged. Supporting text may gain
  "N volumes matched"; the count the user sees for the grid keeps meaning *series shown*.

### 5.4 5c-A tasks

1. `MIGRATION_7_8` + `ComicFtsEntity`/`ComicFtsDao` (`ComicEntity`'s `writer`/`penciller`/`genre`
   fields already exist, from #61); `MigrationTest` pair + chain to 8; commit `8.json`.
2. Scan persists writer/penciller/genre; heal-path comment; `LibraryScanWorkerTest` coverage.
3. `ftsQuery()` + tests; population from both workers; repository switch with `LIKE` fallback;
   `getSeriesWithStatsByIds`.
4. Gate (§10.1).

---

## 5c-B — Series identity

### 5.5 `MIGRATION_8_9`

```sql
-- series library-record overrides (NOT live reading prefs — see D9)
ALTER TABLE series ADD COLUMN sort_name TEXT;
ALTER TABLE series ADD COLUMN custom_color INTEGER;
ALTER TABLE series ADD COLUMN custom_cover_uri TEXT;
```

**`reading_mode_override` / `fit_mode_override` are dropped** (D9). The original plan's own
single-source-of-truth rule makes them dead columns the moment `SeriesSettingsStore` exists, and an
unused column in a shipped schema is a future migration's problem.

### 5.6 Series overrides + per-series settings

- `data/SeriesSettingsStore.kt` — `AppSettingsStore` idiom again, file `series_settings`, behind a
  `@SeriesSettings` qualifier, keyed by `seriesId`. Holds the **live** reading preferences: reading
  mode, direction, fit. This is the single source of truth for those; the Room columns are library
  record only.
- `ui/series/SeriesSettingsSheet.kt` — a **task panel** (`YattaActionSheet`) opened from a row in
  `SeriesSheet`'s existing `SheetTray`.
  Sort name (`YattaField`), custom colour, custom cover (SAF `ACTION_OPEN_DOCUMENT`), and the three
  reading preferences via `YattaSlidingPillToggle`. Note the polish-18 lesson: `YattaSlidingPillToggle`
  fills its width, so it must be **stacked** under its label, never placed as a `Row` sibling.
- `custom_color` must actually be consumed, or it is a settings-shaped no-op: `CoverSeedColor` /
  `CoverPaletteCache` gain an override check ahead of palette extraction. Same for
  `custom_cover_uri` in the cover resolution path. These two wiring tasks are the real work; the
  sheet is the easy half.
- `sort_name` ordering: the four `SeriesDao` queries carrying `ORDER BY … name_key ASC` change to
  `ORDER BY COALESCE(s.sort_name, s.name_key) ASC`. **`sort_name` must be written folded** through
  the same `TextNormalizer.fold` that produces `name_key` — otherwise the two halves of that
  `COALESCE` sort in different spaces (raw "Æon" against folded "aeon") and the grid order goes
  subtly wrong only for series that have an override, which is the hardest kind of bug to notice.
  Fold on write in the repository, not in the query.

### 5.7 5c-B tasks

1. `MIGRATION_8_9` + `SeriesEntity` fields; `MigrationTest` pair + chain to 9; commit `9.json`.
2. `SeriesSettingsStore` + `@SeriesSettings` qualifier + module.
3. `SeriesSettingsSheet`; `sort_name` folded-on-write + the four `ORDER BY` changes.
4. `custom_color` / `custom_cover_uri` consumption in `CoverSeedColor` / `CoverPaletteCache` / the
   cover-resolution path — the half that makes the sheet more than decoration.
5. Gate (§10.1).

---

## 5c-C — Organisation

### 5.8 `MIGRATION_9_10`

```sql
CREATE TABLE IF NOT EXISTS collections (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    icon_name TEXT,
    color INTEGER
);
CREATE TABLE IF NOT EXISTS collection_series_xref (
    collection_id INTEGER NOT NULL,
    series_id INTEGER NOT NULL,
    PRIMARY KEY(collection_id, series_id),
    FOREIGN KEY(collection_id) REFERENCES collections(id) ON DELETE CASCADE,
    FOREIGN KEY(series_id)     REFERENCES series(id)      ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_collection_series_series ON collection_series_xref(series_id);

CREATE TABLE IF NOT EXISTS tags (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL UNIQUE COLLATE NOCASE
);
CREATE TABLE IF NOT EXISTS comic_tag_xref (
    comic_hash TEXT NOT NULL,
    tag_id INTEGER NOT NULL,
    source TEXT NOT NULL DEFAULT 'user',   -- 'genre' (derived, rebuilt on scan) | 'user'
    PRIMARY KEY(comic_hash, tag_id),
    FOREIGN KEY(tag_id) REFERENCES tags(id) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_comic_tag_tag ON comic_tag_xref(tag_id);
```

Two decisions embedded above:

- **`comic_tag_xref.source` discriminates derived from user tags.** Without it, a rescan that
  rebuilds genre-derived tags either wipes user-created ones or leaves stale derived ones forever.
  This is a genuine correction, not decoration.
- **`collection_series_xref` uses `series_id`** with `ON DELETE CASCADE`, plus the merge fix in §5.9.
  `comic_tag_xref` deliberately keys on **`comic_hash`, with no FK to `comics`** — the hash is the
  stable user-data key (`read_progress` does the same) and an FK on it would fight the scan's
  delete/reinsert. The `tag_id` side does get a cascade, so deleting a tag cleans up its links.
  Both cross-refs get an index on their non-leading key, since every read goes the other way
  (all series in a collection, all comics with a tag) and a composite PK only indexes the leader.

Entities/DAOs: `CollectionEntity`, `CollectionSeriesCrossRef`, `TagEntity`, `ComicTagCrossRef`;
`CollectionDao`, `TagDao`.

### 5.9 Collections

- `LibraryRepository` CRUD; a "Collections" rail on library home built as a `LazyRow` of `CoverCard`
  (D6 — `CoverRail` no longer exists); an "Add to collection" task panel from `SeriesSheet`'s tray;
  a `CollectionDetailScreen` reusing `SeriesDetailGrid`'s geometry.
- **Merge safety (D19):** `LibraryRepository.reconcileSeriesMetadata`'s colliding branch reassigns
  comics from `seriesId` to `colliding.id` and leaves the source row empty. Add a
  `CollectionDao.repointSeries(from, to)` call in that same branch, inside the same transaction.
  Without it, a collection quietly points at a series with zero comics — the exact "Air Gear Omnibus
  zero-comic row" shape the 1 Aug audit already flagged as harmless *only because* nothing
  referenced it.

### 5.10 Tags + library filter panel

- Genre-derived tags: on scan, for the comics touched, delete `comic_tag_xref WHERE source='genre'`
  and re-insert from the persisted `comics.genre` (comma/semicolon split, trimmed, empties dropped).
  De-duplication rides on `tags.name`'s `UNIQUE COLLATE NOCASE` — deliberately *not* a
  `TextNormalizer.fold`, which would also strip accents and so need a separate `name_key` column to
  keep a readable display name. Case-insensitive is the right amount of clever here.
  User tags (`source='user'`) are never touched by a scan.
- `ui/library/LibraryFilterSheet.kt` — a **task panel** (`YattaActionSheet`) with tag chips
  (`GlassChip`) and a "Duplicates" chip, opened from a new funnel glyph in `LibraryTopBar`'s resting
  cluster (which already hosts search/manage/rescan/add/settings on `FloatingGlass`).
- `LibraryUiState.Loaded` gains `activeTagIds: Set<Long>` and `duplicatesOnly: Boolean`; filtering
  happens in the DAO query, not in memory.

### 5.11 Duplicates + remove from library

**No schema of its own** — a query, a delete, and a chip. It rides in 5c-C because it shares the
filter panel with tags; if 5c-C is ever cut, this is the one piece worth rescuing on its own.

- `SeriesDao.findDuplicatePairs()` — `GROUP BY series_name, issue_number HAVING COUNT(*) > 1`.
- "Remove from library" needs `ComicDao.deleteById` + `LibraryRepository.removeComicFromLibrary(id)`
  — **row only, never the file**. Note polish-17 deleted `CoverAction.RemoveFromLibrary`; this
  re-introduces the action deliberately, in the duplicates context where it has an obvious meaning.
- Confirmation uses the **inline confirm strip** polish-18 introduced in `ManageLibrariesSheet`, not
  a dialog — `YattaDialog` has no callers left and this must not become its first new one.

### 5.12 5c-C tasks

1. `MIGRATION_9_10` + the four entities/DAOs; `MigrationTest` pair + chain to 10; commit `10.json`.
2. Collections: CRUD, rail, picker panel, detail screen, `repointSeries` in the merge branch.
3. Tags: derive-on-scan with `source`, `LibraryFilterSheet`, DAO-level filtering.
4. Duplicates: `findDuplicatePairs`, chip, `removeComicFromLibrary`, inline confirm.
5. Gate (§10.1).

---

## 5c-D — Data safety

**No migration.** Backup/restore reads the schema and never changes it — which is exactly why this
unit can be deferred indefinitely without leaving a mark, and why it is the first thing to cut if
5c drags.

### 5.13 Backup & restore (L3)

- `data/backup/BackupRepository.kt` + `@Serializable BackupManifest(appVersion, versionCode,
  schemaVersion, createdAt)`.
- **Backup**: `PRAGMA wal_checkpoint(FULL)`, then ZIP `yatta.db` (+ `-wal`, `-shm` if present) and
  every DataStore file — `app_settings`, `comic_settings` (legacy but still the migration
  fallback), `filter_settings`, `series_settings` — to a SAF `ACTION_CREATE_DOCUMENT` target named
  `*.yattabak`. Cover/page-thumb caches are **not** included; they regenerate.
- **Restore**: `ACTION_OPEN_DOCUMENT` → read manifest → enforce **`schemaVersion ≤ current`**
  (reject newer with a clear message; older is fine, Room migrates on next open) → copy files in →
  restart.
- **Restart**: launch `PackageManager.getLaunchIntentForPackage` with
  `FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TASK`, then `Process.killProcess(myPid())`. The new
  task starts a fresh process with a clean Room instance. The "the app will restart" warning is
  shown **before** the copy begins, never after.
- **SAF re-link (D18) — required, not optional.** Persisted URI grants belong to the *install*, not
  the backup. After restore, check each `LibraryEntity.rootUri` against
  `contentResolver.persistedUriPermissions`; roots without a grant are marked, and
  `ManageLibrariesSheet` shows a "Re-link folder" action that runs `ACTION_OPEN_DOCUMENT_TREE` and
  updates that library's `rootUri` in place (keeping its id, so series/comics stay attached).
  Without this, restore produces a library that looks perfect and fails to open a single page.

  > **Re-link is no longer specified here — [[saf-grant-recovery-plan]] owns it** (scoped out
  > 2026-08-07, after Google Auto Backup produced exactly this failure with no `.yattabak` involved).
  > Grants also die on revocation, an unmounted volume and a moved folder, so recovery is not a
  > backup-slice concern. 5c-D **consumes** that plan: build it first, then task 3 below is just
  > "call it after restore".
  >
  > That plan also raised a blocker for this slice: `comicHash` is SHA-256 of the *document URI*
  > (`ComicInput.kt:44`), so restoring to any different path orphans every `read_progress` row even
  > with a correct re-link. **5c-D cannot claim to preserve read progress until that is resolved.**
  > Resolved 2026-08-07 in favour of a content-derived key — [[comic-identity-plan]], which **blocks
  > this slice**. It also takes `MIGRATION_8_9`, leaving `MIGRATION_7_8` to 5c-A Search below — note
  > this collides with 5c-B Series identity's own `MIGRATION_8_9` claim above (§3); that ambiguity
  > predates #61's renumbering and needs resolving whenever comic-identity-plan or 5c-B actually ships
  > first, not here.
- Entry point: a "Backup & restore" group in the existing `SettingsSheet`.

### 5.14 5c-D tasks

1. `BackupRepository` + manifest + the `schemaVersion ≤ current` policy.
2. Restore copy + restart flow, warning shown before the copy.
3. SAF grant check + "Re-link folder" in `ManageLibrariesSheet` — **built by
   [[saf-grant-recovery-plan]]**; here it is only the post-restore call into it.
4. "Backup & restore" group in `SettingsSheet`.
5. Gate (§10.1).

## 6. 5d — Reader power

### 6.1 Slice 1 — bookmarks (`MIGRATION_10_11`)

```sql
CREATE TABLE IF NOT EXISTS bookmarks (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    comic_hash TEXT NOT NULL,
    page_index INTEGER NOT NULL,
    label TEXT,
    created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_bookmarks_hash ON bookmarks(comic_hash);
```

Keyed on `comic_hash`, matching every other piece of user data (`read_progress`, `comic_tag_xref`) —
stable across rescans in a way the autoincrement `id` is not.

- `BookmarkDao`, `BookmarkRepository` (CRUD + `getForComic(comicHash): Flow`).
- `ReaderUiState.Loaded.bookmarked: Boolean` for the current page; `ReaderEvent.ToggleBookmark`.
- **Entry points, respecting the modal grammar (D15):** a working "Bookmark this page" row in
  `PageActionsSheet`'s existing `SheetTray` (replacing the inert row polish-18 removed), and a
  "Bookmarks…" row in the reader overflow opening a **task panel** (`YattaActionSheet`) listing the
  comic's bookmarks with tap-to-seek and swipe-to-delete.
- `SeriesDetailScreen` shows an aggregate count per comic.

### 6.2 Slice 2 — the per-series reading cascade

This is subtler than the old plan admits, because [[reader-direction-resolution-design]] already
shipped a four-rung direction chain. Adding a DataStore per-series direction creates **two**
per-series sources for the same value.

**Decision — five rungs, explicit beats fetched:**

```
1. pinned per-comic pick        (read_progress.direction_pinned)          — existing
2. SeriesSettingsStore          (an explicit "apply to all issues" pick)  — NEW
3. series.reading_direction     (MangaDex-derived / scan-derived)         — existing rung 2
4. ComicInfo.xml  Manga=        (per-file)                                — existing rung 3
5. app default                  (AppSettings)                             — existing rung 4
```

`DirectionOrigin` gains a `SeriesPref` entry between `Pinned` and `Series`. The same insertion
applies to `resolveReadingMode` (window-derived default stays the floor). Both resolvers are pure
and already unit-tested — extend `ReadingDirectionResolverTest` / `ReadingModeResolverTest` one case
per rung, and keep `loadMetadataSummary`'s late-`ComicInfo` guard consistent with the new ordering.

**"Apply to all issues?"** prompt on a manual mode/direction change: shown once per series, with the
"already prompted" flag living in `SeriesSettingsStore` (`${seriesId}_prompted`) so it needs no
schema.

### 6.3 Slice 3 — volume-key paging

Far smaller than specced (D13) — the action type and all three per-mode appliers already exist.

- `MainActivity` regains `dispatchKeyEvent` (Compose's key pipeline does not reliably see hardware
  volume events).
- **Guard, corrected (D12):** the reader is an overlay, not a destination, so
  `navController.currentDestination` is useless here. Add `@Singleton class ReaderPresence` holding
  `MutableStateFlow<Boolean>`, set true/false by a `DisposableEffect` in `ReaderScreen`. The
  intercept fires only when the preference is on **and** `ReaderPresence.isActive`.
- Delivery: `@Singleton ReaderKeyBus(MutableSharedFlow<ReaderKeyAction>)`, collected in
  `ReaderScreenContent` and dispatched into the existing `handlePagedKeyAction` /
  `handleWebtoonKeyAction` / `handleContinuousHorizontalKeyAction`. `VOLUME_DOWN` → `Next`,
  `VOLUME_UP` → `Previous`; the appliers already resolve "next" per reading mode, and
  `keyToReaderAction`'s RTL swap does **not** apply — volume-down means "forward" regardless of
  direction, exactly as `PageDown` does.
- The event is **consumed**, so the system volume UI does not appear. That means no media/ring
  volume while reading with the option on — which is why it is opt-in, in Settings → Reading.

### 6.4 Slice 4 — incognito reading

`ReaderViewModel.incognito: Boolean` (session-scoped, never persisted), toggled from the reader
overflow. While active, suppress **both** write paths: `settingsStore.save()` in `persistSettings()`
*and* in `onCleared()`. Nothing is written, so nothing needs hiding from "Continue reading" — the
absence of a `read_progress` row is the feature. A visible chrome indicator (a pill or a dimmed
tracker) prevents the "why didn't it save my place" support question against yourself.

### 6.5 Slice 5 — app lock (last, cuttable — L2)

- `@Singleton class AppLockManager` — **not** a `@HiltViewModel` (D14): those scopes are mutually
  exclusive and the plan's version does not compile. Holds `locked: StateFlow<Boolean>`, starts
  locked when the preference is on, clears on biometric success, re-locks on `ON_STOP`.
- `LockGate` composable in `ui/YattaApp.kt` (D20) wrapping `YattaNavHost`, inside the theme.
- `BiometricManager.from(context).canAuthenticate(...)` checked before any prompt; if the device
  cannot authenticate, the toggle is disabled with an explanation rather than locking the user out.
- **Open risk — `FragmentActivity`.** `androidx.biometric:biometric:1.1.0`'s `BiometricPrompt`
  requires a `FragmentActivity`; `MainActivity` extends `ComponentActivity`. Either change the base
  class (pulling in `androidx.fragment`, with a regression check on edge-to-edge + the Compose
  overlay) or evaluate `androidx.biometric:biometric-compose:1.4.0-alpha05`, which targets Compose
  directly but is alpha. **Decide at implementation time, on a re-verified version list** — and if
  neither is clean, cut the slice per L2. Nothing else in 5d depends on it.

### 6.6 Tasks

1. Bookmarks: migration + DAO + repo + state/event + tray row + task panel + series count.
2. Cascade: `SeriesPref` rung in both resolvers, `SeriesSettingsStore` consumption, promote prompt.
3. Volume keys: `ReaderPresence`, `ReaderKeyBus`, `dispatchKeyEvent`, Settings toggle.
4. Incognito: suppression on both write paths + chrome indicator.
5. *(cuttable)* App lock: dependency decision, `AppLockManager`, `LockGate`, Settings → Privacy.
6. Gate after every slice.

---

## 7. 5e — S Pen annotation (optional, last)

Built only after 5b–5d are green (L1). Its migration is assigned at ship time — next free above
whatever has shipped, `11 → 12` if every unit above ships in order — and is never folded into an
earlier one. Since 5c-D and app lock carry no schema, cutting either does **not** shift this number;
cutting a 5c unit that does carry one (A, B or C) shifts it down by one per unit cut.

- `AnnotationEntity(id, comic_hash, page_index, strokes_json, created_at, updated_at)` +
  `AnnotationDao` + `AnnotationRepository`. `@Serializable StrokePoint(x, y, pressure)` /
  `AnnotationStroke(points, color, widthPx)`; coordinates are page-normalised 0…1 so strokes are
  correct at any zoom or window size. **kotlinx-serialization is already in the catalog** (D17) —
  this feature adds no dependency at all.
- `AnnotationCanvas` — a transparent `Canvas` above the page. **Pointer arbitration is the whole
  risk**, and there is a working precedent in this exact file: `detectCrossAxisGesture` in
  `ReaderPage.kt` intercepts on `PointerEventPass.Initial` to pre-empt telephoto's Main-pass
  transform detector. The annotation detector uses the same technique, additionally filtering to
  `PointerType.Stylus` so touch continues to pan/zoom untouched.
- A pencil badge on annotated pages in the `PageSelector` grid — the one 5e scope bullet that is
  neither canvas nor gesture, and the only affordance telling you a page *has* ink without opening
  it. `CoverBadges.kt` already owns the badge vocabulary.
- Hover preview on `CoverCard` and `PageThumbnailGrid` cells (D16 — `PageThumbnailItem` no longer
  exists): stylus hover → `Popup` at `offset + (16.dp, -100.dp)`.
- Region-select zoom: stylus long-press + drag draws a rect; on release,
  `zoomableState.animateTo(...)` fills it; a second-finger touch cancels.
- `AnnotationViewModel` with `StartStroke`/`AddPoint`/`EndStroke`/`Undo`/`ClearPage`/`Save`.

---

## 8. Dependencies

| Slice | Library | Coordinate | Version | Notes |
|---|---|---|---|---|
| 5b | — | — | — | `BlurEffect`, `RuntimeShader`, `graphicsLayer`, `ColorMatrix` are all platform/Compose at min SDK 34 |
| 5c | — | — | — | FTS4 is in Android's SQLite and Room; ZIP + SAF are platform |
| 5d app lock | BiometricPrompt | `androidx.biometric:biometric` | **1.1.0** (latest *stable*; `1.4.0-alpha04`, and `biometric-compose:1.4.0-alpha05`, exist) | **Re-verify at implementation time.** Only dependency in the whole phase remainder, and only if the cuttable slice is built |
| 5e | — | — | — | kotlinx-serialization 1.11.0 already present |

Anything added goes in `gradle/libs.versions.toml`; never hardcode a version in a `build.gradle.kts`.

---

## 9. Risks

| # | Risk | Mitigation |
|---|---|---|
| R1 | Full-page `RenderEffect` (denoise/sharpen) forces a ~2560×1600 offscreen buffer and stutters paging | Conditional `graphicsLayer` (never at identity); measure on device; fallback = apply on settle, drop during fling |
| R2 | Auto-crop cannot be done without losing tile fidelity | Spike + hard cut line (L4); never ship the `graphicsLayer` upscale |
| R3 | FTS `MATCH` throws on punctuation-only input | Pure `ftsQuery()` sanitiser with a `LIKE` fallback, unit-tested against `"`, `''`, single chars, empty |
| R4 | Hand-written FTS4 `CREATE VIRTUAL TABLE` diverges from Room's expectation → identity-hash failure at runtime | Build first, diff the exported `7.json`, then finalise the migration; `MigrationTest` proves it |
| R5 | Restored backup references SAF trees the new install cannot read | Grant check + "Re-link folder" flow (§5.13) — treated as required scope, not a nicety |
| R6 | A collection points at a series emptied by the metadata merge | `repointSeries` inside `reconcileSeriesMetadata`'s colliding branch, same transaction |
| R7 | Rescan wipes user-created tags along with derived ones | `comic_tag_xref.source` discriminator; scans only touch `source='genre'` |
| R8 | Volume-key intercept steals volume control app-wide | Double guard (preference **and** `ReaderPresence`); opt-in with the trade stated in the toggle's supporting text |
| R9 | `BiometricPrompt` forces a `MainActivity` base-class change | Decide at implementation time; the slice is cuttable (L2) |
| R10 | Stylus ink fights telephoto for pointer events | Initial-pass interception + `PointerType.Stylus` filter, following `detectCrossAxisGesture` |
| R11 | Credits/genre never populate for an existing library because the fast path skips the source | Documented as a known limitation; they populate on content change or deliberate re-import — no fake heal |
| R12 | Six new modals drift from the two-family grammar | Every new sheet names its family in this plan (§4.4, §5.6, §5.10, §6.1); Roborazzi goldens lock the result |

---

## 10. Verification

Two passes were run over this plan itself before it was committed; §1 is their output. What follows
is the verification of the *work*.

### 10.1 The gate — after every slice, no exceptions

```
.\gradlew.bat ktlintFormat
.\gradlew.bat ktlintCheck
.\gradlew.bat assembleDebug
.\gradlew.bat test
.\gradlew.bat verifyRoborazzi
```

- `JAVA_HOME` **must** point at Android Studio's bundled JBR 21 for `test` / `verifyRoborazzi` (the
  machine default is 24 and Robolectric will not run on it).
- **Never pipe gradle through `tail`/`head`** — it masks a failure as exit 0. Capture gradle's own
  exit code and read the ktlint report file.
- Goldens are **recorded in CI only** (`record-goldens.yml` dispatch). A locally recorded golden
  fails on the runner. If a golden fails legitimately, stop and report — do not re-record.

### 10.2 Unit (JVM)

| Slice | Tests |
|---|---|
| 5b | `PageFilterSpecTest` — identity ⇒ `null` filter; grayscale hits Rec.709 0.213/0.715/0.072; saturation −1 ≡ grayscale; brightness ±1 saturates to white/black; contrast pivots about mid-grey; sepia tint sign. `FilterSettingsStoreTest` round-trip incl. per-comic-over-global fall-through. `ReaderViewModelTest` — `SetFilter` updates state, persistence debounces. `CropBoundsAnalyzerTest` (only if the spike passes) |
| 5c-A | `MigrationTest` `7→8` + chain to 8. `FtsQueryTest` — punctuation-only ⇒ `null`, prefix `*` appended, quotes stripped. `LibraryScanWorkerTest` — credits persist on the slow path, are carried forward (not nulled) on the fast path |
| 5c-B | `MigrationTest` `8→9` + chain to 9. `SeriesSettingsStoreTest` round-trip. `SeriesDaoTest` — `sort_name` ordering, and a folded override sorting in the same space as `name_key` |
| 5c-C | `MigrationTest` `9→10` + chain to 10. Collection CRUD incl. `repointSeries` after a simulated merge. Tag derive/rebuild preserving `source='user'`. `SeriesDaoTest.findDuplicatePairs` |
| 5c-D | `BackupManifestTest` — schema-newer rejected, schema-older accepted. Grant-check logic: a root with no persisted permission is reported as needing a re-link |
| 5d | `MigrationTest` `9→10` + chain to 10. `BookmarkRepositoryTest` (Turbine). `ReadingDirectionResolverTest` / `ReadingModeResolverTest` — one case per rung, incl. `SeriesPref` beating `series.reading_direction`. Volume-key guard: no emission when `ReaderPresence` is false or the preference is off. Incognito: neither `persistSettings()` nor `onCleared()` writes. `AppLockManagerTest` if built |
| 5e | `AnnotationViewModel` stroke CRUD + undo; `StrokePoint` JSON round-trip; `MigrationTest` `10→11` + chain to 11 |

### 10.3 Instrumented + Roborazzi

- Every migration gets its `MigrationTest` pair **and** the full-chain `1 → N` test extended. This
  is the single most-forgotten step in this codebase's history.
- Run instrumented work on the Gradle Managed Device: `.\gradlew.bat pixelTabletApi34DebugAndroidTest`
  (a `pixelTabletApi36` device is also declared, and both are in the test-device group). Filter with
  `-Pandroid.testInstrumentationRunnerArguments.class=…` — the `--tests` flag is **not** accepted by
  the managed-device task. Instrumented tests still do not run in CI: the emulator will not boot on
  those runners.
- New Roborazzi goldens: `FilterSheet`, `SeriesSettingsSheet`, `LibraryFilterSheet`,
  `CollectionDetailScreen`, the bookmarks panel, and the restored-library "re-link" state in
  `ManageLibrariesSheet`. Recorded in CI.

### 10.4 Device matrix — Tab S11 Ultra, per slice

| Slice | What to prove on device |
|---|---|
| 5b | Grayscale/sepia render at every zoom level with no tile artefacts; toggling a filter re-renders **without** evicting the page cache (re-open is instant); denoise and sharpen do not stutter paging (R1); a filter set on comic A does not leak to comic B; global default applies to a comic with no override |
| 5c-A | Search finds a comic by writer and by summary text; typing `"` does not crash (R3); a rescan after editing a file populates that comic's credits |
| 5c-B | A custom sort name reorders the grid, and an accented one lands where the folded key would; a custom colour actually re-tints the sheet and hero; a per-series reading mode survives closing and reopening a different volume |
| 5c-C | Collections rail appears and survives a metadata merge (R6); a rescan keeps user tags and refreshes genre tags (R7); duplicates chip finds a deliberately duplicated file and "Remove from library" leaves the file on disk |
| 5c-D | Backup → wipe app data → restore → **library opens pages** (this is the R5 test, and it is the one that matters); a restored root with no grant offers "Re-link folder" and works after re-linking; a newer-schema backup is refused with a readable message |
| 5d | Bookmark page 12, close, re-open → icon filled and the panel lists it; volume keys page only in the reader and only with the toggle on, and the volume HUD stays hidden (R8); backgrounding with volume paging on restores normal volume control; incognito leaves `read_progress` untouched and the comic absent from Continue reading; app lock (if built) locks on `ON_STOP` and unlocks by biometric |
| 5e | Ink with the S Pen while touch still pans/zooms (R10); strokes persist across re-open and land correctly after a window resize; hover preview follows the pen; region-select zooms and cancels on second-finger touch |

### 10.5 Regression

Unfiltered CBZ / PDF / folder reading must render **identically** to today (5b's identity spec
returns a `null` `ColorFilter` and attaches no `graphicsLayer`, so this is provable, not hopeful).
Phase 3.5 immersion, Phase 4 adaptivity, the shared-element cover→reader flight and the two modal
families must all be unchanged — the 67 existing goldens are the instrument.

---

## 11. Commits

Trunk-based, straight to master, one commit per task. Scope `git add` to the files each task
touches — the working tree regularly carries unrelated changes from parallel sessions; never
`git add -A`.

```
docs(plan): mark the four Phase-5 sub-plans superseded
feat(reader): add the page filter spec and colour matrix
feat(reader): persist filter settings per comic and globally
feat(reader): apply colour filters through telephoto's tile painter
feat(reader): add denoise and sharpen render effects
feat(reader): add the filter sheet
feat(reader): add auto-crop            # only if the spike passes (L4)

feat(db): add the FTS index (v7 → v8)                              # 5c-A — credits columns shipped via #61
feat(scan): persist writer, penciller and genre
feat(library): search through an FTS4 index

feat(db): add the series override columns (v8 → v9)               # 5c-B
feat(library): add per-series settings
feat(library): add series overrides and sort names

feat(db): add collections and tags (v9 → v10)                     # 5c-C
feat(library): add collections
feat(library): add tags and the library filter panel
feat(library): add duplicate detection and remove-from-library

feat(library): add backup and restore                             # 5c-D

feat(reader): add bookmarks                                       # 5d
feat(reader): resolve reading settings through a per-series rung
feat(reader): add volume-key paging
feat(reader): add incognito reading
feat(settings): add app lock            # if built
feat(reader): add S Pen annotation      # if built
```

Each sub-milestone ends with its design doc — `page-filters-design.md`,
`library-power-design.md`, `reader-power-design.md`, `spen-annotation-design.md` — recording what
was **actually** built, including every deviation from this plan. When all four are written,
Phase 5 is closed in `docs/comic-reader-android-plan.md` §6 and `CLAUDE.md`'s status block.

---

## 12. Open questions

1. **Filter entry point.** §4.4 puts "Filters…" in the reader's overflow menu. If device use shows
   filters are reached often enough to deserve their own floating-glass glyph, promoting it is a
   one-line change — worth a look during the 5b device pass rather than deciding now.
2. **Collection granularity.** Series, not individual comics (hence `collection_series_xref`),
   carried forward unchanged from [[library-power-plan]] Q3. Confirm before **5c-C** builds the
   cross-ref, because changing it afterwards is a migration.
3. **Backup and app lock interact.** A `.yattabak` is plaintext by construction. If app lock ships,
   the backup screen should say so plainly rather than implying the lock protects exported data.
   (Carried from [[library-power-plan]] Q2.)
4. **Per-series filter overrides.** [[page-filters-plan]] Q1 asked whether filters need a per-series
   tier ("all Dorohedoro issues in grayscale") on top of global + per-comic. This plan ships
   global + per-comic. Note that once 5c builds `SeriesSettingsStore`, adding a middle rung is
   nearly free — so the honest answer is "defer, and revisit after 5c", not "no".
5. **App-lock grace period.** [[reader-power-plan]] Q1: v1 re-locks immediately on `ON_STOP`, which
   is what most biometric-locked apps do. A configurable grace period (re-lock after N minutes
   backgrounded) is deferred. Only relevant if the cuttable slice is built at all.
