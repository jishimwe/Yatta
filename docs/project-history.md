---
type: reference
tags:
  - type/reference
---

# Yatta — Project History

What has shipped, in the words it was recorded in.

Moved out of `CLAUDE.md`'s **Current Status** on 2026-08-10, per [[bug-tracking-plan]] Decision 1.
That section had grown to ~150 lines of shipped-work prose that loaded into every session, and it was
demonstrably stale (toolchain, released version, and phase state all wrong at once). History belongs
in a document you read on purpose; `CLAUDE.md` keeps orientation only.

**This file is narrative, not state.** Nothing here is a claim about what is currently true of the
code — for that, read the code, the latest audit ([[project-state-2026-08-10]]), or the open issues.
Entries are preserved as written at the time, with editorial corrections marked `[Note: …]`.

## Phases 0–3, and the redesign waves

- Phase 0 foundations, Phase 1 reader engine (CBZ/Folder/PDF, spreads, webtoon, fit modes, resume),
  Phase 2 library (Room DB, background scan worker, series-grouped cover grid, series detail,
  ComicInfo.xml parsing, cover thumbnails), Phase 3 design & motion (Bricolage Grotesque, brand
  palette, design-system tokens, cover-driven palette theming, CoverCard home rails,
  SharedTransitionLayout cover→reader transition, Haze glass reader chrome, reduced-motion/
  high-contrast accessibility).
- **Library Redesign** — HeroCarousel with crossfading blurred backdrop + auto-advance, Hanken
  Grotesk dual-typeface, overlay-title covers, pinned cluster FAB, `selectHeroContent`/
  `selectFeaturedComic` selectors, series detail HeroBackdrop header.
- **Reader Immersion** — `ImmersiveReaderEffect` true fullscreen + cutout melt, `BoundaryOverpull`
  series-continuity over-pull with peek panel, `PageSelector` expandable thumbnail grid replacing the
  bare slider, `selectAdjacentComics` pure neighbour lookup, spread-slider calibration fix via
  `leadPageForSlot`, webtoon/continuous page reporting.
- **Reader Gestures** — drag-down-to-dismiss with `graphicsLayer` + `PredictiveBackHandler`, drag-up
  page grid via an Initial-pass cross-axis detector, long-press page-actions sheet with Share/Info/
  SetAsCover/Bookmark-stub, `CoverThumbnailExtractor` pageIndex param, FileProvider share pipeline.
- **Page Thumbnails v2 fix** — `ComicSource.pageThumbnail` contract, direct small-bitmap PDF render
  eliminating OOM, `downscaleStreamToJpeg` two-pass stream decode, `PageThumbnailStore`
  generate-closure + `AtomicLong` O(1) eviction counter, `ReaderViewModel` reading-cache pollution
  removed, grid `heightIn` cap, `comicKey` `produceState` re-keying.
- **Reader Tracker** — cover-seeded `PageTracker` scrub bar (numerals row, hairline rail, scrub card,
  RTL/webtoon-aware) plus `CoverSeedColor` reader theming — see [[reader-tracker-plan]].

## Phase 5 slices and Phase 6

- **Archive Formats Phase 5a** — CBR/CB7/CBT via `RarComicSource`/`SevenZipComicSource`/
  `TarComicSource`, `ConvertComicWorker` repack-to-CBZ — see [[archive-formats-design]].
- **Ship-to-Device Phase 6** — release keystore wiring with a release-scoped fail-loud gate, R8 +
  resource shrinking with verified keep rules, a `:baselineprofile` Macrobenchmark module, the
  tag-triggered `release.yml` CI workflow, follow-on release-automation script + v1.0.1 versioning.
  **Complete** — v1.0.4 proved the pipeline end-to-end (keystore decode → signed build → apksigner →
  checksum → GitHub Release) on 2026-07-18 — see [[ship-to-device-design]].
  [Note: v1.0.5 and v1.0.6 shipped after this was written; v1.0.6 is the build audited on device.]
- **Metadata Fetch** — shipped standalone ahead of the rest of Phase 5: MangaDex network client
  (Retrofit + kotlinx.serialization), `MetadataMatchScreen` search/match-review UI, lossless
  `CbzMetadataWriter` write-back (`ZipFile.copyRawEntries` + temp-then-replace via the shared
  `ArchiveWriteBack` helper), `MetadataWriteWorker` batch write-back with Room `v1→v2` migration +
  series rename/merge reconciliation, and a standalone `MetadataEditScreen` manual editor (later
  reworked into a sheet) — see [[metadata-fetch-design]].
- **CI & Release** — reusable `verify.yml`, push/PR `ci.yml`, hardened `release.yml` with a
  version/tag-drift check + apksigner verify + checksums, dependabot — see [[ci-release-design]].

## The §12 polish backlog

Wave 1 shipped 2026-07-01/02, the rest through 2026-08-03.

- **Polish wave 1** — cover resolution `COVER_THUMB_TARGET_PX = 960` + cache migration (see
  [[cover-resolution-design]]); `CoverBadge` volume/page-count + `CoverCheckBadge` read badges;
  series read affordances via `CoverCard` `primaryAction` + pure `selectReadTarget`;
  `SeriesPageGridScreen` with a shared `PageThumbnailGrid` extracted from `PageSelector` + reader
  `startPage` nav; recently-added grouped by series via `selectRecentlyAddedSeries` + a full-screen
  `RecentlyAddedScreen`; `ComicDisplayName` smart display titles — see the `polish-03`…`polish-06`/
  `polish-08` plans.
- **Cover Layout Revisit** — fresh-pass `CoverCard` overlay-slot contract: `CoverTitleStyle`
  Caption/Overlay, sealed `CoverPrimaryAction` Read/Grid replacing the old boolean/lambda params,
  `YattaShapes.action` 48 dp touch targets, `CoverCardMinWidth = 160.dp` unifying library/
  series-detail/recently-added grid geometry, dead `CoverRail`/`ProgressRing`/`Elevation` removed —
  see [[polish-10-cover-layout-revisit-design]].
- **Cover Long-Press Actions** — `CoverActionsSheet` + pure `CoverAction`/`seriesCoverActions`/
  `comicCoverActions` mirroring the reader's `PageActionsSheet`, shared `SheetAction` row extracted
  to `designsystem/`, `CoverCard` `combinedClickable` long-press, series-detail's on-cover `MoreVert`
  overflow removed and folded into the sheet, `LibraryRepository` mark-read/unread at comic and
  series scope — see [[polish-11-cover-long-press-actions-design]].
- **Multiple Library Roots** — `addLibraryRoot` appends instead of replacing,
  `LibraryViewModel`/`RecentlyAddedViewModel` union all roots via new library-agnostic DAO queries,
  aggregate `ScanState` across roots, `ManageLibrariesSheet` with confirmed per-root remove,
  `getLibraryForSeries`/`getLibraryById` replacing `getFirstLibrary()` so write-back/convert/rescan
  target a comic's own root — no schema change — see [[polish-12-multiple-library-roots-design]].
- **Metadata Edit Sheet** — `MetadataEditScreen` nav destination replaced by an inline
  `MetadataEditSheet`/`MetadataEditSheetContent` opened from `SeriesDetailScreen`; fields regrouped
  into Identity/Credits & details/Reading sections with a segmented Unset/LTR/RTL control;
  `MetadataEditViewModel` assisted-injected on `comicId`; new reusable
  `rememberScopedViewModelStoreOwner` in `designsystem/` gives the sheet's ViewModel a
  fresh-per-open lifecycle (delegating `HasDefaultViewModelProviderFactory` to the screen's real owner
  so Hilt's DI graph still resolves) — see [[polish-13-metadata-edit-sheet-design]].
  [Note: subsequently deleted outright, folded into `ComicSheet`'s edit mode by Unified Modals.]
- **Unified Controls** — shared `YattaButton`/`YattaField`/action-sheet component set consolidating
  ad-hoc buttons across library/series-detail/reader chrome; seed-contrast guardrail v5; theme-level
  root `Surface` fix for the `LocalContentColor = Color.Black` trap that made text unreadable over
  cover-derived palettes; 24 vendored Phosphor icon drawables behind `YattaIcons` — closes the §12
  button-uniformization and clarity-pass backlog items.
- **Reader Bottom Chrome** (polish-15) — floating-glass reader dock replacing the old bottom bar;
  fixes the glass-tint anchoring bug, previously only 1.05:1 contrast over white paper;
  `PageTrackerTrack` split out of `PageTracker`.
- **Utility Surfaces** (polish-17) — theme-level `Surface` fix for the `LocalContentColor =
  Color.Black` trap that made match-screen titles invisible; `YattaField` replacing M3 `TextField`
  across the metadata editor; `YattaActionSheet` `leading`/`supporting` header slots + `SheetCover` +
  pure `ComicFilePath.folderLabel`, with `CoverAction.Info`/`RemoveFromLibrary` deleted; the match
  flow de-navigated — `MetadataMatchScreen` and its route replaced by a `YattaBottomSheet` search
  sheet plus **match mode on the series-detail grid** (`MatchMode`/`rememberMatchMode`,
  `MatchModeCoverCard`, glass `MatchModeBar`, `CoverSelection`), `SeriesDetailScreenContent` split
  585 → three files, `MetadataMatchViewModel` assisted-injected and split from `MetadataMatchState`,
  `ToggleSeriesOnly` → batch `SetSeriesOnlyForAll` — see [[polish-17-utility-surfaces-design]]. It
  also surfaced a `VolumeMatcher` report (1 of 27 volumes match despite correct issue numbers), later
  investigated and resolved as **not a bug** (MangaDex's licensed-stripped aggregate for the test
  series; `VolumeMatcherTest`/`MetadataApplierTest` now lock the honest behaviour in).
- **Library Search** (polish-14) — `FloatingGlassSearchField` + extracted `ui/library/LibraryTopBar.kt`
  retire `DockedSearchBar`; the resting cluster (search/manage/rescan/add) migrates onto
  `FloatingGlass`; clear (×) + live match count; a `TextFieldState`-owned edit buffer fixes a
  character-scrambling bug from round-tripping through the VM's `StateFlow`; shipped as an
  `AnimatedContent` cross-fade rather than the `sharedBounds` morph stretch — see
  [[polish-14-library-search-design]]; device-verified 2026-07-18.
- **Modal Content Pass** (polish-18) — content-only follow-up to unified-modals: `ComicSheet` view
  mode gains a working Continue/Read/Read-again row (pure `comicSheetReadState`), a page-progress
  readout, `FlowRow` genre chips (pure `splitGenres`), de-duplicated header facts, an actionable
  error state (`ComicSheetEvent.Retry`), and Share/Show-in-files rows; edit mode's lock toggle moves
  onto `YattaField`'s new `labelTrailing` slot and reset becomes a non-reflowing row under the field;
  `PageActionsSheet` gains an identity header (thumbnail + `seriesVolumeLabel`), loses its inert
  `Info`/`Bookmark` rows, and gains Save-to-gallery/Copy-image (4 new vendored Phosphor icons);
  `CoverActionsSheet`'s series case gains Match-metadata/Read-next/Open-series/Rescan
  (`Series.completedCount` fixes the header's redundant status line); `ManageLibrariesSheet` gains
  per-root comic/series counts (`LibraryRepository.getLibraryStats`, two new DAO queries), a
  human-readable path (`ComicFilePath.rootLabel`), per-root rescan, and an inline remove-confirm strip
  that retires the app's last `YattaDialog` caller; `MetadataMatchSheetContent` gains a content-sized
  ceiling (`YattaActionSheet`'s new optional `maxHeightFraction`), result-card skeletons, a "no match"
  exit, and an identity header off the *local* series — see [[polish-18-modal-content-design]];
  **device-verified 2026-07-19** against real library data, catching and fixing one real layout bug
  (`YattaSlidingPillToggle`'s internal `fillMaxWidth()` starving a `Row`-sibling text column — fixed
  by stacking instead of siding).
- **Settings Surface** (polish-19) — the §12 backlog's first settings screen: `AppSettingsStore`
  (Preferences DataStore) behind a constructor-injected `AppSettings` model; theme-root `YattaApp()`
  extracted from `MainActivity` feeding a `reduceMotionOverride` into `YattaTheme` via pure
  `effectiveReducedMotion` (system OR app override); a gear entry point in the library top bar
  opening a `GlassSheet` `SettingsSheet`/`SettingsSheetContent` with three groups — Storage (cache
  size readout + Clear), Reading (default LTR/RTL direction consumed by `ReaderViewModel`'s per-comic
  fallback), Appearance (reduce motion toggle) — see [[polish-19-settings-design]].
- Three earlier-drafted polish plans closed out as byproducts of other work rather than dedicated
  passes: **polish-01** (drag-to-dismiss reveal) resolved by the motion-grounding overlay
  restructure — the reader is an `AnimatedContent` overlay above the still-composed library/series
  screen, so the drag/predictive-back backdrop fade now reveals real content; **polish-02** (series
  cover tracks the in-progress volume) resolved by a `SeriesDao` `COALESCE` subquery added alongside
  the multiple-library-roots work; **polish-09** (string externalisation audit) closed clean on
  re-audit, no `strings.xml` changes needed. **polish-07** (taller hero — a tuning spike) closed
  2026-07-18: on-device review confirmed the existing `rememberHeroHeight()` proportion (`0.40f`/
  `(220.dp, 600.dp)`) already reads as a focal point without crowding the grid — no parameter change
  made.

## Phase 4 — window adaptivity

- **Task 0 + Pillar A** — `configChanges` resize survival; window-width-driven spread ⇄ single default
  replacing the old orientation check, landscape-aspect gated; reading-mode pin only on an explicit
  user pick; Room `v2 → v3` — see [[window-adaptivity-plan]]; device-verified 2026-07-18.
  [Note: written when Pillars B/C/D were unstarted. They were subsequently built — Pillar B (the
  list-detail scaffold) was **rejected on device evidence**, it crushed the editorial library into a
  narrow column beside an empty pane, so series detail stays a pushed route. Task 10 remains open.]

## The modal / motion / correctness waves (2026-07-20 → 08-03)

Several of these shipped from a plan with **no design doc written** — flagged per entry.

- **Anchored modals** — `AnchoredGlassSheet`: modals open from their origin with predictive back and
  origin-pivoted motion. Most close paths previously had *no* exit at all, and the exit must play
  **before** `onDismiss` because `ComicSheet`'s VM is scoped outside its sheet, hence
  `LocalModalDismissRequest` — plan only, [[anchored-modals-plan]].
- **Modal grammar** — design-language §6 names two modal families (**object sheets** vs **task
  panels**) with shared `ObjectSheetHeader`/`TaskPanelHeader`; `SeriesSheet` promoted into
  `ui/series/` retiring `CoverActionsSheet`; pure `SeriesFacts`/`ComicFacts` formatters; fixes the
  tablet close-affordance bug — see [[modal-grammar-design]].
- **Live glass motion** — Haze only re-samples on **placement** passes, so animated glass must move
  *and resize* in the layout phase (`offset{}` + `layout{}`), never `graphicsLayer` translate/scale;
  constant child constraints mean relayout ≠ text reflow, and `requiredWidth` centres overflow.
- **Hero marquee** — a shared `YattaHero` (poster title + ghost numeral) for both the library and
  series heroes; a pinned hero's ground must sit **above** the grid. Exposed a `ComicDao` bug where
  `numberKind`/`year`/`edition` were only ever written on insert — plan only, [[hero-marquee-plan]].
- **Matching v2 + chapter-aware matching** — `VolumeMatcher` routes by `NumberKind` and keeps a
  chapter→volume index; landed as the combined commit `494487a` with polish-19 — plans only,
  [[metadata-matching-v2-plan]], [[chapter-aware-matching-plan]].
- **Match review diff** — see [[match-review-diff-design]].
- **`ComicNameParser` hardening** — parser rewrite + a `ComicDisplayName.isRestatement()` fix that
  stopped raw filenames leaking into series-detail; format is now detected by **magic bytes, not
  extension** — see [[comic-name-parser-design]].
- **Reader direction resolution** — a four-rung chain (pinned pick → `series.reading_direction` →
  `ComicInfo.xml` `Manga=` → app default) with the `ComicInfo` side effect kept out of the CAS loop —
  see [[reader-direction-resolution-design]].
- **Overlay title legibility** (polish-20) — white-on-art needs black alpha ≥ 0.535 for AA; the old
  scrim was transparent exactly where the text sat, so the ramp had to become a dp-sized sibling
  **above** the text, and it hugs a one-line title — see [[polish-20-overlay-title-legibility-design]].
- **Page filters — Phase 5b** (2026-08-05, `15b676d`…`1d46296`) — the first unit of
  [[phase5-remainder-plan]] to ship; **no schema change, no new dependency**. Grayscale/sepia/
  brightness/contrast/saturation compose into one `ColorMatrix` (`model/PageFilterSpec.kt`, pure and
  JVM-tested) applied through **telephoto's own per-tile `colorFilter`** — never
  `graphicsLayer { colorFilter }`, which is documented to force a full-page offscreen buffer. Denoise
  (`BlurEffect`) and sharpen (a Laplacian AGSL `RuntimeShader`, held in a `@Singleton` because its
  compile is ~50 ms, reaching the page via `LocalSharpenShader`) take a **conditional**
  `graphicsLayer` attached only when actually needed, so `PageFilterSpec.None` attaches nothing and
  unfiltered reading is byte-identical to the pre-5b path. **Auto-crop shipped — the L4 spike
  passed**: telephoto exposes no crop API, and the obvious `graphicsLayer` scale would magnify
  already-decoded tiles, so the crop rides on a custom `CroppedContentScale` + `CropAlignment`
  (`ui/reader/CropTransform.kt`) that drive telephoto's own tile grid, decoding **at** the cropped
  resolution; the box comes from a pure `analyzeCropBounds` over a 128 px decode, with a 2 % content
  tolerance so a speck of dust cannot anchor the crop and a 25 % floor rejecting implausible boxes —
  every failure path degrades to `CropBounds.Full`, never an error. `FilterSettingsStore` persists
  per-comic → global → `None` behind a `@FilterSettings` qualifier, with a `"set"` sentinel per scope
  and a 400 ms debounce whose `null`-on-open emission is what stops a still-debouncing edit landing
  under the next comic's id — see [[page-filters-design]].
- **Reader display panel** (2026-08-05) — settled on the fifth build. The defect was never the
  container, it was the **captions**: a group label over each control, stacked, is what a settings
  form *is*, at any width or palette. A new `GlassSegmentedControl` deletes them — the selected
  segment carries the word, the rest carry only a glyph, and the control holds its parent's width so
  the panel never reflows. The panel is one anchored `YattaBottomSheet`, 300 dp, no title, three rows
  (mode · fit · a circle row of auto-crop/filters/page-actions with the ✕ at the far end); 11 new
  Phosphor glyphs in two families (mode = page shapes, fit = arrows); `GlassChoiceChip`,
  `ReaderDisplayPanelSections` and five strings deleted; `SheetTray` gains shared `RecessFill`/
  `RecessBorder`. **A fourth build that deleted the container entirely — controls unfolded as loose
  chrome — was rejected: it swapped one floating shape for five on a screen already carrying four.**
  Design-language §6 gains "controls that state their own value", which records both halves. Also
  fixes `showComicInfo`, absent from both `LoadedReader` guard lists since the sheet was added.
  **Device-verified 2026-08-05** portrait/landscape, LTR/RTL, all four modes, seeded and
  accent-fallback covers — see [[reader-display-panel-design]]; [[reader-display-panel-plan]] is
  superseded. The **page-filter panel one level down got the same anatomy pass in the same session**:
  rows are `label · rail · value` instead of caption-over-control; **bipolar rails fill outward from
  the centre**, killing the bug where a neutral 0 painted half the rail and read as "50 % on"; the
  slider is hand-rolled (`PageFilterSlider.kt`) because a custom Material `track`/`thumb` needs
  `@ExperimentalMaterial3Api`, which this codebase opts into nowhere; grayscale/sepia/sharpen become
  one row of new `GlassToggleChip`s instead of three `ListItem` switches; pure `filterValueLabel` +
  `PageFilterFormatTest`.
- **Audit housekeeping** (2026-08-03) — heals `comics.year`/`edition` on rescan, which required
  dropping `MediumDetector`'s `year == null` clause or 126 labels would have silently gained a year
  suffix; corrects `CLAUDE.md`'s Phase 4 block; splits `LibraryScreenContent`/`ComicSheetContent`
  under the line cap; `AnchoredGlassSheet`'s split deliberately deferred — see
  [[audit-housekeeping-plan]].
- **Auto Backup scope** (2026-08-07) — `data_extraction_rules.xml` was still the empty IDE template,
  i.e. "back up everything", so uninstall/reinstall silently restored `yatta.db` + `files/thumbs2`
  while the SAF grants died with the install: a library that renders perfectly from cached covers and
  opens nothing. `dumpsys backup` on the Tab S11 logged 25 `Start restore at install` events. Now an
  **allowlist** carrying only `filesDir/datastore` (prefs are plain values; the DB is capability
  references); `backup_rules.xml` + `android:fullBackupContent` deleted as dead at minSdk 34. Fixes
  the restore cause only — revocation, unmounted volumes and moved folders reach the same dead end,
  which is [[saf-grant-recovery-plan]].
- **SAF grant recovery** (2026-08-07) — the half config can't fix. New `LibraryHealth` per root
  (`Healthy`/`GrantMissing`) computed on **every** library load by `LibraryHealthChecker` off
  `SafPermissions.hasReadGrant`, because revocation and an unmounted volume leave nothing to detect
  after the fact; `RestoreDetector`'s `noBackupFilesDir` sentinel (the one thing a restore cannot
  carry) only picks the *wording*, never the gate. `LibraryRepository.relinkLibrary` re-points
  `libraries.root_uri` **in place** — `removeLibrary` cascades and would destroy every series, comic,
  lock and progress row — reporting `AlreadyLinked` rather than violating the unique index, then
  rescans that root alone. `ManageLibrariesSheet` grows a notice + Reconnect on the affected row only
  (its Rescan swaps to Reconnect, since rescanning a grantless root just fails), and the reader
  finally branches on `SecurityException` instead of falling through to the generic open-failed
  string. Health rides the per-root stats flow via a new `PerRootFacts` so the outer `combine` stays
  inside its 5-flow overload. See [[saf-grant-recovery-plan]].
- **Settings surface audit + its two passes** (2026-08-08) — a static audit of `ui/settings/`,
  re-read adversarially by a second pass, found 26 items; the artifact's own verdict on the surface's
  shape is **settings stays a modal `GlassSheet`**. The hub/route propositions were argued down: a hub
  triples the tap cost of the app's most-used setting, five of its six live previews can't be built,
  and "never tall enough to scroll" is false (~500 dp against `AnchoredGlassSheet`'s 0.7 cap, ~252 dp
  on a phone in landscape). The graduation trigger is **not** row count — it is Backup & restore (5e)
  and Diagnostics (crash-visibility) *specifically*, because a file picker and a stack trace each want
  a full screen; those become routes the sheet hands off to. The work divided five ways, and the two
  highest-consequence findings were **not in the settings package at all**:
  - **Cache eviction** — `PageExtractionCache.evictComic`/`PageThumbnailStore.evictComic` had **zero**
    production callers despite the latter's KDoc mandating one, so a file rewritten at the same path
    served stale pages forever (identity is `comicIdFor(uri)` — location, not content). Now called
    from `LibraryScanWorker` on a `content_signature` mismatch (**no schema change** — the column and
    the branch already existed) and from `ConvertComicWorker` after `ArchiveWriteBack.replaceInPlace`,
    which preserves URI/hash *on purpose* and is therefore the strongest case; its rescan enqueue is
    guarded by `library != null` and silently no-ops. `MetadataWriteWorker` deliberately does **not**
    evict (ComicInfo.xml-only rewrite, pages byte-identical) — commented so nobody "fixes" it. Plus
    two latent bugs the wiring would have exposed: `clear()` reset the byte counter absolutely instead
    of by delta (a racing evict drove it negative, which disables the Clear button), and both stores'
    `clear()` walked raw `listFiles()` instead of the `.tmp`-filtering `entries()`.
  - **Auto Backup** — the allowlist included `filesDir/datastore` wholesale, carrying the legacy
    `comic_settings` store (still Room's lazy-migration fallback), so a restore resurrected
    pre-uninstall read progress through the very door the DB exclusion exists to close. Now enumerated
    per file: `app_settings` in; `comic_settings` and `filter_settings` out (the latter's per-comic
    keys are URI-derived and orphan permanently). The comment's `series_settings` store never existed.
  - **Modal anchors** resolve live: `ModalAnchor` became a sealed `Live(key)`/`Fixed(rect)`, and
    `AnchoredGlassSheet` reads `GlassModalController.anchorFor` at *placement* time. Rotation doesn't
    recreate the Activity, so a press-time `Rect` survived into a differently-shaped window and the
    panel jumped to where the button used to be. Works because `anchors` is a `mutableStateMapOf`.
    `Fixed` exists only for the reader's page long-press, which anchors on a touch point with no
    stable key.
  - **settings-truth** — every control now tells the truth: title language was a **dead control**
    (nothing read `title_language` back) and is wired at both sites, write-back *and* match
    candidates; the storage row said "cover" and measured `cacheDir` only, now split into page-cache
    and cover-thumbnail rows with a new `CoverThumbnailStore`, and clearing covers also nulls
    `comics.cover_thumb_path` or every row points at a deleted file; sizes refresh per open via cold
    flows (they were read once in `init` on a VM that outlives the sheet); the sheet **scrolls**; and
    `SettingsFormat` is localised. `StorageState` (`Calculating`/`Ready`/`Failed`) replaces a `Long?`
    that meant both "scanning" and "failed". Dead `canonicalTitle` deleted rather than invented.
  - **settings-language** — both pills became `GlassSegmentedControl`; `YattaSlidingPillToggle` gains
    `Role.RadioButton` + `selectableGroup()` + a required `groupName` (TalkBack previously never said
    which option was selected, on either control) and so does `GlassSegmentedControl`, which the audit
    had wrongly held up as the model; a new `SheetToggleRow` announces as one `Role.Switch` node
    instead of two; 5 new Phosphor glyphs; the page-cache Clear becomes tonal (a recovery tool,
    deliberately no confirm gate — the strip stays on the expensive cover row). **GMD-verified 15/15**
    on the semantics suite. See [[settings-truth-design]] and [[settings-language-design]].
- **Toolchain: AGP 9.1.0 · Gradle 9.3.1 · compileSdk 37** (2026-08-08) — forced, not chosen. A
  dependabot batch merged `androidx.hilt` 1.4.0 + `hilt-navigation-compose` 1.4.0 onto master without
  CI completing; both publish AAR metadata requiring compileSdk 37 and AGP 9.1.0, as does the
  `lifecycle-runtime-compose` 2.11.0 the 1.4.0 line pulls in transitively, and AGP 9.1.0 then requires
  Gradle 9.3.1 — so all three move together or the build stays down. Two traps, both now in
  [[dependencies]]: **compileSdk 37 is `release(37) { minorApiLevel = 0 }`**, because API 37 ships
  minor-versioned as `platforms/android-37.0` and a bare `release(37)` asks for a hash that does not
  exist; and `concurrent-futures` needed a `constraints {}` block, since `work-runtime` puts 1.1.0 on
  `debugRuntimeClasspath` while the bumped `androidx.test.ext:junit` wants 1.2.0 on
  `androidTestRuntimeClasspath` and AGP resolves the two consistently. That last one is invisible
  locally unless you run `lintDebug` — `assembleDebug`, `testDebugUnitTest` and even
  `compileDebugAndroidTestKotlin` all stay green. Equally, `lintDebug` does **not** compile
  androidTest sources, so the full local gate is
  `ktlintCheck assembleDebug testDebugUnitTest lintDebug compileDebugAndroidTestKotlin` — the two
  catch different things and neither subsumes the other.
  [Note: superseded 2026-08-10 by AGP 9.3.1 / Gradle 9.5.0 / KSP 2.3.6, committed in `7e17362`.]

## Test layer

Built 2026-08-01/02; counts as of 2026-08-08.

Three layers — **729 unit**, **147 instrumented** (GMD + physical), **76 Roborazzi goldens**. Gradle
Managed Devices mean instrumented suites no longer need a hand-attached tablet; `verifyRoborazzi` is a
blocking CI gate; goldens are recorded in CI only. **Every suite the plan named is built.** The layer
found five real defects, including `MigrationTest` never having passed (schema assets unwired) and PNG
point-sampling in the downscaler (**fixed** via `ImageDecoder.setTargetSize`). Two gaps remain, both
blocked rather than unbuilt: `LibraryScanWorker`'s SAF tree walk (`MANAGE_DOCUMENTS` + cross-UID
hosting) and instrumented tests in CI (the emulator will not boot on these runners). See
[[test-layer-design]].

## Audits

Point-in-time project audits live at `docs/project-state-<YYYY-MM-DD>.md`:
[[project-state-2026-07-05]], [[project-state-2026-07-18]], [[project-state-2026-08-10]] (the first
with an on-device pass).
