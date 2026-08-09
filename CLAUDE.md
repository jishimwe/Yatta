# Yatta

The most beautiful, fastest, highest-fidelity **local** comic reader on Android — tablet-first — that respects your files and your metadata. Reads CBZ/folders/PDF (Tier 1) with subsampled high-fidelity zoom, a gallery-like library, and proper `ComicInfo.xml` metadata.

> Full product vision, market analysis, and phased roadmap: `docs/comic-reader-android-plan.md`.

## Quick Reference

**Before starting work, read the relevant docs:**
- 🏗️ **New feature?** → Read [[process]] first
- 📦 **Adding dependencies?** → Read [[dependencies]] first
- 💻 **Writing code?** → Reference [[style-guide]] and [[coding-guidelines]]
- 🏛️ **Architecture questions?** → Read [[architecture]]
- 🗺️ **The product plan** → `docs/comic-reader-android-plan.md`

## Project Essentials

- **Package**: `com.jpishimwe.yatta`
- **Min SDK**: 34 | **Target SDK**: 36
- **Language**: Kotlin 2.2.10 (bundled by AGP 9)
- **UI**: Jetpack Compose + Material 3 (Expressive) + Compose Adaptive
- **Architecture**: MVVM, single Activity, package-by-feature
- **Build**: AGP 9.1.0, Gradle 9.3.1, compileSdk 37, Kotlin DSL, Gradle wrapper

## Core Tech Stack

| Category        | Library                            | Version    |
|-----------------|------------------------------------|------------|
| DI              | Hilt                               | 2.60.1     |
| DB              | Room                               | 2.8.4 (schema **v6**) |
| Preferences     | DataStore (preferences)            | 1.2.1      |
| Background work | WorkManager                        | 2.11.2     |
| Images          | Coil 3                             | 3.1.0      |
| Zoom / fidelity | telephoto (sub-sampling image)     | 0.19.0     |
| Adaptive UI     | material3-adaptive                 | 1.2.0      |
| Color           | Palette KTX                        | 1.0.0      |
| Navigation      | Navigation Compose                 | 2.9.0      |
| KSP             | KSP                                | 2.3.5      |
| Tests           | JUnit 5 + Turbine + MockK          | 6.1.2 / 1.2.1 / 1.14.9 |
| Screenshots     | Robolectric + Roborazzi            | 4.16.1 / 1.70.0 |
| Glass           | Haze                               | 1.6.7      |

Format/decode libraries (PDFium for PDF, Commons Compress for CB7/CBT, junrar + native unrar for CBR) are added **behind the `ComicSource` interface** in the phase that needs them (PDF Phase 1; CBR/CB7/CBT Phase 5). **See `docs/dependencies.md` for full stack details and AGP 9 compatibility notes.**

## Build Commands

This is a Kotlin/Android comic-reader project. When making UI, rendering, or animation changes, always verify with a clean build (`.\gradlew.bat assembleDebug`) before reporting success.

```bash
.\gradlew.bat assembleDebug        # Build debug APK
.\gradlew.bat test                 # Unit tests (JUnit 6 platform + vintage)
.\gradlew.bat verifyRoborazzi      # Screenshot goldens (JVM, no device) — CI gate
.\gradlew.bat compareRoborazzi     # Local golden diff, eyeball only — never commit its output
.\gradlew.bat pixelTabletApi34DebugAndroidTest  # Instrumented on a Gradle Managed Device
.\gradlew.bat pixelTabletApi36DebugAndroidTest  # …same, on the API 36 GMD
.\gradlew.bat tabletsGroupDebugAndroidTest      # Both GMDs in one run
.\gradlew.bat connectedAndroidTest # Instrumented on an attached device
.\gradlew.bat ktlintFormat         # Auto-fix formatting
.\gradlew.bat ktlintCheck          # Lint check
.\gradlew.bat --stop               # Kill daemons (file locks)
```

**Robolectric needs JDK 21** — if the machine default is newer, point `JAVA_HOME` at Android
Studio's bundled JBR before running `test` / `verifyRoborazzi`. Goldens are **recorded in CI only**
(dispatch `record-goldens.yml`); a golden recorded locally will fail verification on the runner.

### Git Hooks

A tracked `pre-push` hook (`.githooks/pre-push`) runs `ktlintCheck` and blocks the push if it
fails — mirrors `verify.yml`'s first check so unformatted code never leaves the machine. One-time
setup per clone:

```bash
git config core.hooksPath .githooks
```

## Project Structure

Single-module, package-by-feature. The package layout below mirrors the eventual multi-module
target in `docs/comic-reader-android-plan.md` §5, so features can be extracted into Gradle
modules later without reshuffling code. (Multi-module split is a deliberate, deferred decision.)

```
app/src/main/java/com/jpishimwe/yatta/
├── ui/                 # Screens, composables, ViewModels
│   ├── YattaApp.kt     # Theme root (settings → YattaTheme → nav host); MainActivity is 17 lines
│   ├── theme/          # Color, Theme, Type (pure theme definitions)
│   ├── designsystem/   # Reusable components, tokens, motion (→ :core:designsystem)
│   ├── library/        # Cover grid, series detail, search (→ :feature:library)
│   ├── comic/          # ComicSheet — the comic object sheet (view · act · edit)
│   ├── series/         # SeriesSheet — the series object sheet
│   ├── reader/         # The reading surface (→ :feature:reader)
│   ├── metadata/       # MangaDex match flow + ComicInfo.xml write-back (→ :feature:metadata)
│   ├── settings/       # Settings sheet
│   └── navigation/     # NavGraph, routes, adaptive scaffolding
├── reader/             # Reader engine (→ :core:reader-engine)
│   ├── ComicSource.kt  # The one interface the whole app reads through
│   ├── source/         # ZipComicSource, FolderComicSource, PdfComicSource, ...
│   └── decode/         # Off-thread decode, subsample, prefetch, memory caps
├── data/               # Repositories, Room, DataStore, scanning (→ :core:data)
│   ├── local/          # Room database, DAOs, entities
│   └── scan/           # SAF tree enumeration, WorkManager scan
├── domain/             # Models + use-cases, platform-agnostic (→ :core:domain)
├── model/              # Data classes (Comic, Series, Page, ReadProgress, ...)
└── di/                 # Hilt modules
```

## Quick Guidelines

### Naming
- Composables: `PascalCase` (e.g., `LibraryScreen`, `ReaderScreen`)
- ViewModels: `FeatureViewModel` (e.g., `ReaderViewModel`)
- Repositories: `FeatureRepository` (e.g., `LibraryRepository`)
- State: `FeatureUiState` (e.g., `ReaderUiState`)
- Comic sources: `<Format>ComicSource` (e.g., `ZipComicSource`)

### Patterns
- **State hoisting**: ViewModels own state, composables receive it
- **Testable composables**: Every `FooScreen()` needs `FooScreenContent()` for testing
- **StateFlow over LiveData**: Always use `StateFlow` for reactive state
- **Sealed interfaces**: For state variants and events
- **One interface to read through**: All formats implement `ComicSource`; the reader UI never knows which one it's using
- **Decode off the main thread**: Never block paging; subsample then tile-zoom (telephoto)

### File Organization
- One top-level composable per file
- ViewModels in same package as screen
- Max 300 lines per file

**See `docs/style-guide.md` for complete coding standards.**

## Commit Format

```
<type>(<scope>): <subject>

<body>
```

**Types**: `feat`, `fix`, `docs`, `refactor`, `test`, `chore`, `build`
**Scopes**: `reader`, `library`, `metadata`, `scan`, `decode`, `ui`, `designsystem`, `db`, `nav`, `settings`

**Examples:**
```
feat(reader): add two-page spread mode for landscape tablets
fix(decode): correct EXIF orientation on rotated pages
docs(library): add SAF scanning feature plan
```

## Documentation Structure

```
CLAUDE.md              # This file
docs/
├── Home.md            # Obsidian vault entry point (links every working doc)
├── comic-reader-android-plan.md   # The product plan (vision, market, phases)
├── process.md         # Implementation workflow
├── architecture.md    # MVVM + reader-engine pattern details
├── dependencies.md    # Tech stack & compatibility
├── style-guide.md     # Coding conventions (project-specific)
├── coding-guidelines.md # Official Android/Compose/Kotlin guidelines
├── token-optimization.md          # Working efficiently with Claude Code
├── project-state-<YYYY-MM-DD>.md  # Point-in-time audits (07-05, 07-18)
└── features/
    └── <feature-name>/
        ├── <feature-name>-plan.md    # Before implementation
        └── <feature-name>-design.md  # After implementation
```

### Obsidian Doc Format

All docs (except `CLAUDE.md`) start with YAML frontmatter. Use the correct `type` for each file:

**Guide / reference docs** (`docs/*.md`):
```yaml
---
type: guide          # or: reference, overview, home
tags:
  - type/guide
---
```

**Feature plan / design docs** (`docs/features/<name>/*.md`):
```yaml
---
type: plan           # or: design
feature: <feature-name>
status: planned      # planned | in-progress | complete | implemented
tags:
  - type/plan
  - status/planned
  - feature/<feature-name>
---
```

Cross-references inside docs:
- **`.md` files** → use `[[wikilinks]]` (filename without extension). Obsidian resolves these; Claude reads by real path.
- **Non-`.md` files** (`.kt`, `.toml`, `.kts`, etc.) → use backtick inline code (e.g., `` `app/build.gradle.kts` ``).

## AI Instructions

### Start Here

1. **Clarify first**: If a request is ambiguous, ask questions before proceeding
2. **Read relevant docs**: Check the list at the top for what to read
3. **Follow the process**: See `docs/process.md` for the step-by-step workflow

### Key Principles

- **Read before changing**: Always examine existing code first
- **Incremental builds**: Build after each layer (deps → models → engine → repo → VM → UI → tests)
- **Explain as you go**: Before each layer, briefly explain what and why
- **Stay focused**: No drive-by refactors, only requested changes
- **Use version catalog**: Never hardcode dependency versions
- **Fidelity is the product**: For the reader, correctness of decode/scale/zoom beats cleverness. Never nearest-neighbor scale; never load a whole archive into memory.

### When to Stop and Ask

- Request is ambiguous or has multiple valid interpretations
- Multiple approaches exist (present options with trade-offs)
- A design decision will significantly affect future features (e.g., the `ComicSource` contract, the Room schema, reading-direction model)
- Unsure about scope boundaries

### Quality Checklist

Before marking any work complete:
- ✅ `ktlintFormat` / `ktlintCheck` clean
- ✅ `assembleDebug` succeeds
- ✅ `test` passes
- ✅ `verifyRoborazzi` passes if the change is visual (a green `test` does **not** prove previews render)
- ✅ Instrumented suites pass if the change touches decode, Room, Workers or a screen
- ✅ Follows naming conventions
- ✅ Testable composable pattern used
- ✅ No hardcoded strings
- ✅ Design doc complete (if applicable)

## Current Status

- **Phase**: Phase 4 close-out, then the Phase 5 remainder. The §12 polish backlog is **closed** —
  wave 1 shipped 2026-07-01/02, the rest through 2026-08-03 (see Done below); the design/modal/motion
  waves that followed it are recorded there too. Phase 4 (window adaptivity) is **implementation-complete and
  device-verified 2026-08-01** on a real Tab S11 Ultra — Task 0, Pillar A, Pillar C and Pillar D are
  all shipped; Pillar B (the list-detail scaffold) was built and **rejected on device evidence**, it
  crushed the editorial library into a narrow column beside an empty pane, so series detail stays a
  pushed route. **Task 10 is the only open task** (write `window-adaptivity-design.md`, run the Tab
  S11 verification matrix, flip the phase markers — see [[window-adaptivity-plan]]).
  Phase 6 (ship-to-device) is **complete**: v1.0.4 shipped end-to-end through the CI/release pipeline
  (keystore decode → signed build → apksigner → checksum → GitHub Release) on 2026-07-18 — the
  secret-bearing/device-bound steps are done (see [[ship-to-device-design]], [[ci-release-design]]).
- **Done**: Phase 0 foundations, Phase 1 reader engine (CBZ/Folder/PDF, spreads, webtoon, fit modes, resume), Phase 2 library (Room DB, background scan worker, series-grouped cover grid, series detail, ComicInfo.xml parsing, cover thumbnails), Phase 3 design & motion (Bricolage Grotesque, brand palette, design-system tokens, cover-driven palette theming, CoverCard home rails, SharedTransitionLayout cover→reader transition, Haze glass reader chrome, reduced-motion/high-contrast accessibility), Library Redesign (HeroCarousel with crossfading blurred backdrop + auto-advance, Hanken Grotesk dual-typeface, overlay-title covers, pinned cluster FAB, selectHeroContent/selectFeaturedComic selectors, series detail HeroBackdrop header), Reader Immersion (ImmersiveReaderEffect true fullscreen + cutout melt, BoundaryOverpull series-continuity over-pull with peek panel, PageSelector expandable thumbnail grid replacing bare slider, selectAdjacentComics pure neighbour lookup, spread-slider calibration fix via leadPageForSlot, webtoon/continuous page reporting), Reader Gestures (drag-down-to-dismiss with graphicsLayer + PredictiveBackHandler, drag-up page grid via Initial-pass cross-axis detector, long-press page-actions sheet with Share/Info/SetAsCover/Bookmark-stub, CoverThumbnailExtractor pageIndex param, FileProvider share pipeline), Page Thumbnails v2 fix (ComicSource.pageThumbnail contract, direct small-bitmap PDF render eliminating OOM, downscaleStreamToJpeg two-pass stream decode, PageThumbnailStore generate-closure + AtomicLong O(1) eviction counter, ReaderViewModel reading-cache pollution removed, grid heightIn cap, comicKey produceState re-keying), Archive Formats Phase 5a (CBR/CB7/CBT via `RarComicSource`/`SevenZipComicSource`/`TarComicSource`, `ConvertComicWorker` repack-to-CBZ — see [[archive-formats-design]]), Ship-to-Device Phase 6 (release keystore wiring with a release-scoped fail-loud gate, R8 + resource shrinking with verified keep rules, `:baselineprofile` Macrobenchmark module, tag-triggered `release.yml` CI workflow, follow-on release-automation script + v1.0.1 versioning; **complete** — v1.0.4 proved the pipeline end-to-end (keystore decode → signed build → apksigner → checksum → GitHub Release) on 2026-07-18 — see [[ship-to-device-design]]), Reader Tracker (cover-seeded `PageTracker` scrub bar — numerals row, hairline rail, scrub card, RTL/webtoon-aware — plus `CoverSeedColor` reader theming — see [[reader-tracker-plan]]), Polish wave 1 (cover resolution `COVER_THUMB_TARGET_PX = 960` + cache migration — see [[cover-resolution-design]]; `CoverBadge` volume/page-count + `CoverCheckBadge` read badges; series read affordances via CoverCard `primaryAction` + pure `selectReadTarget`; `SeriesPageGridScreen` with shared `PageThumbnailGrid` extracted from `PageSelector` + reader `startPage` nav; recently-added grouped by series via `selectRecentlyAddedSeries` + full-screen `RecentlyAddedScreen`; `ComicDisplayName` smart display titles — see the `polish-03`…`polish-06`/`polish-08` plans), Metadata Fetch (shipped standalone ahead of the rest of Phase 5 — MangaDex network client (Retrofit + kotlinx.serialization), `MetadataMatchScreen` search/match-review UI, lossless `CbzMetadataWriter` write-back (`ZipFile.copyRawEntries` + temp-then-replace via the shared `ArchiveWriteBack` helper), `MetadataWriteWorker` batch write-back with Room `v1→v2` migration + series rename/merge reconciliation, and a standalone `MetadataEditScreen` manual editor (later reworked into a sheet — see the
  Metadata Edit Sheet entry below) — see [[metadata-fetch-design]]), Cover Layout
  Revisit (fresh-pass `CoverCard` overlay-slot contract — `CoverTitleStyle` Caption/Overlay,
  sealed `CoverPrimaryAction` Read/Grid replacing the old boolean/lambda params, `YattaShapes.action`
  48 dp touch targets, `CoverCardMinWidth = 160.dp` unifying library/series-detail/recently-added
  grid geometry, dead `CoverRail`/`ProgressRing`/`Elevation` removed — see
  [[polish-10-cover-layout-revisit-design]]), Cover Long-Press Actions (`CoverActionsSheet` +
  pure `CoverAction`/`seriesCoverActions`/`comicCoverActions` mirroring the reader's
  `PageActionsSheet`, shared `SheetAction` row extracted to `designsystem/`, `CoverCard`
  `combinedClickable` long-press, series-detail's on-cover `MoreVert` overflow removed and folded
  into the sheet, `LibraryRepository` mark-read/unread at comic and series scope — see
  [[polish-11-cover-long-press-actions-design]]), Multiple Library Roots (`addLibraryRoot` appends
  instead of replacing, `LibraryViewModel`/`RecentlyAddedViewModel` union all roots via new
  library-agnostic DAO queries, aggregate `ScanState` across roots, `ManageLibrariesSheet` with
  confirmed per-root remove, `getLibraryForSeries`/`getLibraryById` replacing `getFirstLibrary()` so
  write-back/convert/rescan target a comic's own root — no schema change — see
  [[polish-12-multiple-library-roots-design]]; on-device manual verification still outstanding, no
  emulator available in the implementing session), Metadata Edit Sheet (`MetadataEditScreen` nav
  destination replaced by inline `MetadataEditSheet`/`MetadataEditSheetContent` opened from
  `SeriesDetailScreen`, matching `CoverActionsSheet`/`ManageLibrariesSheet`; fields regrouped into
  Identity/Credits & details/Reading sections with a segmented Unset/LTR/RTL control;
  `MetadataEditViewModel` assisted-injected on `comicId` via `@HiltViewModel(assistedFactory = ...)`;
  new reusable `rememberScopedViewModelStoreOwner` in `designsystem/` gives the sheet's ViewModel a
  fresh-per-open lifecycle (delegates `HasDefaultViewModelProviderFactory` to the screen's real owner
  so Hilt's DI graph still resolves) — see [[polish-13-metadata-edit-sheet-design]]; on-device manual
  verification still outstanding, no emulator available in the implementing session), Window Adaptivity
  Phase 4 Task 0 + Pillar A (`configChanges` resize survival; window-width-driven spread ⇄ single
  default replacing the old orientation check, landscape-aspect gated; reading-mode pin only on an
  explicit user pick; Room `v2 → v3` — see [[window-adaptivity-plan]]; device-verified 2026-07-18;
  Pillars B/C/D not started, and Pillar B's own plan is known-stale against the current nav model —
  refresh it before building), Unified Controls (shared `YattaButton`/`YattaField`/action-sheet
  component set consolidating ad-hoc buttons across library/series-detail/reader chrome; seed-contrast
  guardrail v5; theme-level root `Surface` fix for the `LocalContentColor = Color.Black` trap that made
  text unreadable over cover-derived palettes; 24 vendored Phosphor icon drawables behind `YattaIcons`
  — closes the §12 button-uniformization and clarity-pass backlog items), Reader Bottom Chrome
  (polish-15 — floating-glass reader dock replacing the old bottom bar; fixes the glass-tint anchoring
  bug, previously only 1.05:1 contrast over white paper; `PageTrackerTrack` split out of `PageTracker`),
  CI & Release (reusable `verify.yml`, push/PR `ci.yml`, hardened `release.yml` with version/tag-drift
  check + apksigner verify + checksums, dependabot — see [[ci-release-design]]; proven end-to-end
  2026-07-18 — see the Ship-to-Device entry above), Utility Surfaces
  (polish-17 — theme-level `Surface` fix for the `LocalContentColor = Color.Black` trap that made
  match-screen titles invisible; `YattaField` replacing M3 `TextField` across the metadata editor;
  `YattaActionSheet` `leading`/`supporting` header slots + `SheetCover` + pure `ComicFilePath.folderLabel`,
  with `CoverAction.Info`/`RemoveFromLibrary` deleted; the match flow de-navigated — `MetadataMatchScreen`
  and its route replaced by a `YattaBottomSheet` search sheet plus **match mode on the series-detail
  grid** (`MatchMode`/`rememberMatchMode`, `MatchModeCoverCard`, glass `MatchModeBar`, `CoverSelection`),
  `SeriesDetailScreenContent` split 585 → three files, `MetadataMatchViewModel` assisted-injected and
  split from `MetadataMatchState`, `ToggleSeriesOnly` → batch `SetSeriesOnlyForAll` — see
  [[polish-17-utility-surfaces-design]]; **never run on a device — no emulator in the implementing
  session** — it also surfaced a `VolumeMatcher` report (1 of 27 volumes match despite correct issue
  numbers), later investigated and resolved as **not a bug** (MangaDex's licensed-stripped aggregate
  for the test series; `VolumeMatcherTest`/`MetadataApplierTest` now lock the honest behaviour in),
  Motion Grounding (six-rule motion grammar folded into
  [[design-language-plan]] §7; `Motion.kt` gains `spatialRect`/`spatialIntOffset`/`effectsIntSize`/
  `effectsColor`/`fastDp`; new `CoverSharedElement.kt` (`Modifier.coverSharedElement`) fixes the
  shared-element corner-pop by clipping the in-flight overlay to the resting shape, adopted by
  `CoverCard`/`SeriesHeader`/`HeroCoverThumb`/reader `CoverOverlay`; new `YattaTransitions.kt`
  (`routeEnter/Exit`, `overlayEnter/Exit`, `chromeIn/Out`) replaces navigation-compose's 700 ms
  default cross-fade and the reader-overlay's scale-fighting-shared-element transition; reader
  `Loading→Loaded` crossfade + `ReaderGestureState.commitExit()` unifies button-back/gesture-back/
  drag-down into one recede; library `Loading` gets a structural `LibrarySkeleton()`, hero backdrop
  gets a Coil crossfade + synchronous `CoverPaletteCache.peek()` seed; `comic-cover-$hash` family
  completed (volume cards, continue-reading hero tome) — see [[motion-grounding-design]]; **never
  run on a device — no emulator in the implementing session — the 7-item manual choreography
  checklist is still outstanding**), Unified Modals (in-window `GlassModalHost`/`GlassSheet`/
  `GlassDialog` replacing Material's `ModalBottomSheet`/`AlertDialog` with live Haze-blurred glass —
  every existing sheet/dialog inherited it with zero call-site changes; new `ui/comic/` package's
  combined `ComicSheet` (view · act · edit) replaces `CoverActionsSheet`'s comic case **and** the
  now-fully-deleted `MetadataEditSheet`/`MetadataEditViewModel`/`MetadataFieldSections`; per-field
  locks (`comics.locked_fields`, Room `3→4`) shield a field from the next MangaDex overlay
  (`MetadataApplier` gates on `MetadataWriteItem.lockedFields`, re-read from Room per item at write
  time); reset-to-fetched via `series.fetched_json`; title FLIP + staggered edit-field reveal;
  reader's `PageActionsSheet` gains "Comic info…" using `ReaderUiState.Loaded.comicId` — see
  [[unified-modals-design]]; **never run on a device — no emulator in the implementing session**),
  Library Search (`FloatingGlassSearchField` + extracted `ui/library/LibraryTopBar.kt` retire
  `DockedSearchBar`; resting cluster (search/manage/rescan/add) migrates onto `FloatingGlass`; clear
  (×) + live match count; `TextFieldState`-owned edit buffer fixes a character-scrambling bug from
  round-tripping through the VM's `StateFlow`; shipped as an `AnimatedContent` cross-fade rather than
  the `sharedBounds` morph stretch — see [[polish-14-library-search-design]]; device-verified
  2026-07-18). Three earlier-drafted polish plans also closed out, each as a byproduct of other work
  rather than a dedicated pass: **polish-01** (drag-to-dismiss reveal) resolved by the
  motion-grounding overlay restructure — the reader is an `AnimatedContent` overlay above the
  still-composed library/series screen, so the drag/predictive-back backdrop fade now reveals real
  content; **polish-02** (series cover tracks the in-progress volume) resolved by a `SeriesDao`
  `COALESCE` subquery added alongside the multiple-library-roots work; **polish-09** (string
  externalisation audit) closed clean on re-audit, no `strings.xml` changes needed. **polish-07**
  (taller hero — a tuning spike) closed 2026-07-18: on-device review confirmed the existing
  `rememberHeroHeight()` proportion (`0.40f`/`(220.dp, 600.dp)`) already reads as a focal point
  without crowding the grid — no parameter change made. Modal Content Pass (polish-18 — content-only
  follow-up to unified-modals: `ComicSheet` view mode gains a working Continue/Read/Read-again row
  (pure `comicSheetReadState`), a page-progress readout, `FlowRow` genre chips (pure `splitGenres`),
  de-duplicated header facts, an actionable error state (`ComicSheetEvent.Retry`), and Share/
  Show-in-files rows; edit mode's lock toggle moves onto `YattaField`'s new `labelTrailing` slot and
  reset becomes a non-reflowing row under the field; `PageActionsSheet` gains an identity header
  (thumbnail + `seriesVolumeLabel`), loses its inert `Info`/`Bookmark` rows, and gains Save-to-gallery/
  Copy-image (4 new vendored Phosphor icons); `CoverActionsSheet`'s series case gains Match-metadata/
  Read-next/Open-series/Rescan (`Series.completedCount` fixes the header's redundant status line);
  `ManageLibrariesSheet` gains per-root comic/series counts (`LibraryRepository.getLibraryStats`,
  two new DAO queries), a human-readable path (`ComicFilePath.rootLabel`), per-root rescan, and an
  inline remove-confirm strip that retires the app's last `YattaDialog` caller; `MetadataMatchSheetContent`
  gains a content-sized ceiling (`YattaActionSheet`'s new optional `maxHeightFraction`), result-card
  skeletons, a "no match" exit, and an identity header off the *local* series — see
  [[polish-18-modal-content-design]]; **device-verified 2026-07-19** against real library data,
  catching and fixing one real layout bug (`YattaSlidingPillToggle`'s internal `fillMaxWidth()`
  starving a `Row`-sibling text column — fixed by stacking instead of siding), Settings Surface
  (polish-19 — the §12 backlog's first settings screen: `AppSettingsStore` (Preferences DataStore)
  behind a constructor-injected `AppSettings` model; theme-root `YattaApp()` extracted from
  `MainActivity` feeding a `reduceMotionOverride` into `YattaTheme` via pure `effectiveReducedMotion`
  (system OR app override); a gear entry point in the library top bar opening a `GlassSheet`
  `SettingsSheet`/`SettingsSheetContent` with three groups — Storage (cache size readout + Clear),
  Reading (default LTR/RTL direction consumed by `ReaderViewModel`'s per-comic fallback), Appearance
  (reduce motion toggle) — see [[polish-19-settings-design]]; **never device-verified**, no emulator
  in the implementing session).
- **Done since polish-19** (2026-07-20 → 08-03, the modal/motion/correctness waves; several shipped
  from a plan with **no design doc written** — flagged below):
  **Anchored modals** (`AnchoredGlassSheet` — modals open from their origin with predictive back and
  origin-pivoted motion; most close paths previously had *no* exit at all, and the exit must play
  **before** `onDismiss` because `ComicSheet`'s VM is scoped outside its sheet, hence
  `LocalModalDismissRequest` — plan only, [[anchored-modals-plan]]).
  **Modal grammar** (design-language §6 names two modal families — **object sheets** vs **task
  panels** — with shared `ObjectSheetHeader`/`TaskPanelHeader`; `SeriesSheet` promoted into `ui/series/`
  retiring `CoverActionsSheet`; pure `SeriesFacts`/`ComicFacts` formatters; fixes the tablet
  close-affordance bug — see [[modal-grammar-design]]).
  **Live glass motion** (Haze only re-samples on **placement** passes, so animated glass must move
  *and resize* in the layout phase — `offset{}` + `layout{}`, never `graphicsLayer` translate/scale;
  constant child constraints mean relayout ≠ text reflow, `requiredWidth` centres overflow).
  **Hero marquee** (shared `YattaHero` — poster title + ghost numeral — for both the library and
  series heroes; a pinned hero's ground must sit **above** the grid; exposed a `ComicDao` bug where
  `numberKind`/`year`/`edition` were only ever written on insert — plan only, [[hero-marquee-plan]]).
  **Matching v2 + chapter-aware matching** (`VolumeMatcher` routes by `NumberKind` and keeps a
  chapter→volume index; landed as the combined commit `494487a` with polish-19 — plans only,
  [[metadata-matching-v2-plan]], [[chapter-aware-matching-plan]]).
  **Match review diff** (see [[match-review-diff-design]]).
  **`ComicNameParser` hardening** (parser rewrite + `ComicDisplayName.isRestatement()` fix that
  stopped raw filenames leaking into series-detail; format now detected by **magic bytes, not
  extension** — see [[comic-name-parser-design]]).
  **Reader direction resolution** (a four-rung chain — pinned pick → `series.reading_direction` →
  `ComicInfo.xml` `Manga=` → app default — with the `ComicInfo` side effect kept out of the CAS
  loop — see [[reader-direction-resolution-design]]).
  **Overlay title legibility** (polish-20 — white-on-art needs black alpha ≥ 0.535 for AA; the old
  scrim was transparent exactly where the text sat, so the ramp had to become a dp-sized sibling
  **above** the text, and it hugs a one-line title — see [[polish-20-overlay-title-legibility-design]]).
  **Page filters — Phase 5b** (2026-08-05, `15b676d`…`1d46296` — the first unit of
  [[phase5-remainder-plan]] to ship; **no schema change, no new dependency**. Grayscale/sepia/
  brightness/contrast/saturation compose into one `ColorMatrix` (`model/PageFilterSpec.kt`, pure and
  JVM-tested) applied through **telephoto's own per-tile `colorFilter`** — never
  `graphicsLayer { colorFilter }`, which is documented to force a full-page offscreen buffer.
  Denoise (`BlurEffect`) and sharpen (a Laplacian AGSL `RuntimeShader`, held in a `@Singleton`
  because its compile is ~50 ms, reaching the page via `LocalSharpenShader`) take a **conditional**
  `graphicsLayer` attached only when actually needed, so `PageFilterSpec.None` attaches nothing and
  unfiltered reading is byte-identical to the pre-5b path. **Auto-crop shipped — the L4 spike passed**:
  telephoto exposes no crop API, and the obvious `graphicsLayer` scale would magnify already-decoded
  tiles, so the crop rides on a custom `CroppedContentScale` + `CropAlignment`
  (`ui/reader/CropTransform.kt`) that drive telephoto's own tile grid, decoding **at** the cropped
  resolution; the box comes from a pure `analyzeCropBounds` over a 128 px decode, with a 2 % content
  tolerance so a speck of dust cannot anchor the crop and a 25 % floor rejecting implausible boxes —
  every failure path degrades to `CropBounds.Full`, never an error. `FilterSettingsStore` persists
  per-comic → global → `None` behind a `@FilterSettings` qualifier, with a `"set"` sentinel per scope
  and a 400 ms debounce whose `null`-on-open emission is what stops a still-debouncing edit landing
  under the next comic's id — see [[page-filters-design]].)
  **Reader display panel** (2026-08-05 — settled on the fifth build. The defect was never the
  container, it was the **captions**: a group label over each control, stacked, is what a settings
  form *is*, at any width or palette. New `GlassSegmentedControl` deletes them — the selected segment
  carries the word, the rest carry only a glyph, and the control holds its parent's width so the
  panel never reflows. The panel is one anchored `YattaBottomSheet`, 300 dp, no title, three rows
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
  `PageFilterFormatTest`.)
  **Audit housekeeping** (2026-08-03 — heals `comics.year`/`edition` on rescan, which required
  dropping `MediumDetector`'s `year == null` clause or 126 labels would have silently gained a year
  suffix; corrects this file's Phase 4 block; splits `LibraryScreenContent`/`ComicSheetContent` under
  the line cap; `AnchoredGlassSheet`'s split deliberately deferred — see [[audit-housekeeping-plan]]).
  **Auto Backup scope** (2026-08-07 — `data_extraction_rules.xml` was still the empty IDE template,
  i.e. "back up everything", so uninstall/reinstall silently restored `yatta.db` + `files/thumbs2`
  while the SAF grants died with the install: a library that renders perfectly from cached covers and
  opens nothing. `dumpsys backup` on the Tab S11 logged 25 `Start restore at install` events. Now an
  **allowlist** carrying only `filesDir/datastore` (prefs are plain values; the DB is capability
  references); `backup_rules.xml` + `android:fullBackupContent` deleted as dead at minSdk 34. Fixes
  the restore cause only — revocation, unmounted volumes and moved folders reach the same dead end,
  which is [[saf-grant-recovery-plan]].)
  **SAF grant recovery** (2026-08-07 — the half config can't fix. New `LibraryHealth` per root
  (`Healthy`/`GrantMissing`) computed on **every** library load by `LibraryHealthChecker` off
  `SafPermissions.hasReadGrant`, because revocation and an unmounted volume leave nothing to detect
  after the fact; `RestoreDetector`'s `noBackupFilesDir` sentinel (the one thing a restore cannot
  carry) only picks the *wording*, never the gate. `LibraryRepository.relinkLibrary` re-points
  `libraries.root_uri` **in place** — `removeLibrary` cascades and would destroy every series, comic,
  lock and progress row — reporting `AlreadyLinked` rather than violating the unique index, then
  rescans that root alone. `ManageLibrariesSheet` grows a notice + Reconnect on the affected row only
  (its Rescan swaps to Reconnect, since rescanning a grantless root just fails), and the reader finally
  branches on `SecurityException` instead of falling through to the generic open-failed string.
  Health rides the per-root stats flow via a new `PerRootFacts` so the outer `combine` stays inside
  its 5-flow overload. **Not device-verified, and `ManageLibrariesSheetGoldenTest` has no recorded
  golden yet** — see [[saf-grant-recovery-plan]]. **That golden was recorded 2026-08-08**, as a
  by-product of the settings goldens below.)
  **Settings surface audit + its two passes** (2026-08-08 — a static audit of `ui/settings/`, re-read
  adversarially by a second pass, found 26 items; the artifact's own verdict on the surface's shape
  is **settings stays a modal `GlassSheet`**. The hub/route propositions were argued down: a hub
  triples the tap cost of the app's most-used setting, five of its six live previews can't be built,
  and "never tall enough to scroll" is false (~500 dp against `AnchoredGlassSheet`'s 0.7 cap, ~252 dp
  on a phone in landscape). The graduation trigger is **not** row count — it is Backup & restore (5e)
  and Diagnostics (crash-visibility task 9) *specifically*, because a file picker and a stack trace
  each want a full screen; those become routes the sheet hands off to. The work divided five ways,
  and the two highest-consequence findings were **not in the settings package at all**:
  **(1) Cache eviction** — `PageExtractionCache.evictComic`/`PageThumbnailStore.evictComic` had
  **zero** production callers despite the latter's KDoc mandating one, so a file rewritten at the same
  path served stale pages forever (identity is `comicIdFor(uri)` — location, not content). Now called
  from `LibraryScanWorker` on a `content_signature` mismatch (**no schema change** — the column and
  the branch already existed) and from `ConvertComicWorker` after `ArchiveWriteBack.replaceInPlace`,
  which preserves URI/hash *on purpose* and is therefore the strongest case; its rescan enqueue is
  guarded by `library != null` and silently no-ops. `MetadataWriteWorker` deliberately does **not**
  evict (ComicInfo.xml-only rewrite, pages byte-identical) — commented so nobody "fixes" it. Plus two
  latent bugs the wiring would have exposed: `clear()` reset the byte counter absolutely instead of by
  delta (a racing evict drove it negative, which disables the Clear button), and both stores' `clear()`
  walked raw `listFiles()` instead of the `.tmp`-filtering `entries()`.
  **(2) Auto Backup** — the allowlist included `filesDir/datastore` wholesale, carrying the legacy
  `comic_settings` store (still Room's lazy-migration fallback), so a restore resurrected pre-uninstall
  read progress through the very door the DB exclusion exists to close. Now enumerated per file:
  `app_settings` in; `comic_settings` and `filter_settings` out (the latter's per-comic keys are
  URI-derived and orphan permanently). The comment's `series_settings` store never existed.
  **(3) Modal anchors** resolve live: `ModalAnchor` became a sealed `Live(key)`/`Fixed(rect)`, and
  `AnchoredGlassSheet` reads `GlassModalController.anchorFor` at *placement* time. Rotation doesn't
  recreate the Activity, so a press-time `Rect` survived into a differently-shaped window and the panel
  jumped to where the button used to be. Works because `anchors` is a `mutableStateMapOf`. `Fixed`
  exists only for the reader's page long-press, which anchors on a touch point with no stable key.
  **(4) settings-truth** — every control now tells the truth: title language was a **dead control**
  (nothing read `title_language` back) and is wired at both sites, write-back *and* match candidates;
  the storage row said "cover" and measured `cacheDir` only, now split into page-cache and
  cover-thumbnail rows with a new `CoverThumbnailStore`, and clearing covers also nulls
  `comics.cover_thumb_path` or every row points at a deleted file; sizes refresh per open via cold
  flows (they were read once in `init` on a VM that outlives the sheet); the sheet **scrolls**; and
  `SettingsFormat` is localised. `StorageState` (`Calculating`/`Ready`/`Failed`) replaces a
  `Long?` that meant both "scanning" and "failed". Dead `canonicalTitle` deleted rather than invented.
  **(5) settings-language** — both pills became `GlassSegmentedControl`; `YattaSlidingPillToggle` gains
  `Role.RadioButton` + `selectableGroup()` + a required `groupName` (TalkBack previously never said
  which option was selected, on either control) and so does `GlassSegmentedControl`, which the audit
  had wrongly held up as the model; new `SheetToggleRow` announces as one `Role.Switch` node instead of
  two; 5 new Phosphor glyphs; the page-cache Clear becomes tonal (a recovery tool, deliberately no
  confirm gate — the strip stays on the expensive cover row). **GMD-verified 15/15** on the semantics
  suite. See [[settings-truth-plan]] and [[settings-language-plan]]; the audit's Pass 3 is an
  unstarted backlog. **No part of either pass has been seen on a device.**)
  **Toolchain: AGP 9.1.0 · Gradle 9.3.1 · compileSdk 37** (2026-08-08 — forced, not chosen. A
  dependabot batch merged `androidx.hilt` 1.4.0 + `hilt-navigation-compose` 1.4.0 onto master without
  CI completing; both publish AAR metadata requiring compileSdk 37 and AGP 9.1.0, as does the
  `lifecycle-runtime-compose` 2.11.0 the 1.4.0 line pulls in transitively, and AGP 9.1.0 then requires
  Gradle 9.3.1 — so all three move together or the build stays down. Two traps, both now in
  `docs/dependencies.md`: **compileSdk 37 is `release(37) { minorApiLevel = 0 }`**, because API 37
  ships minor-versioned as `platforms/android-37.0` and a bare `release(37)` asks for a hash that does
  not exist; and `concurrent-futures` needed a `constraints {}` block, since `work-runtime` puts 1.1.0
  on `debugRuntimeClasspath` while the bumped `androidx.test.ext:junit` wants 1.2.0 on
  `androidTestRuntimeClasspath` and AGP resolves the two consistently. That last one is invisible
  locally unless you run `lintDebug` — `assembleDebug`, `testDebugUnitTest` and even
  `compileDebugAndroidTestKotlin` all stay green. Equally, `lintDebug` does **not** compile androidTest
  sources, so the full local gate is
  `ktlintCheck assembleDebug testDebugUnitTest lintDebug compileDebugAndroidTestKotlin` — the two
  catch different things and neither subsumes the other.)
- **Test layer** (2026-08-01/02, counts current as of 2026-08-08): three layers — **729 unit**,
  **147 instrumented** (GMD + physical), **76 Roborazzi goldens**. Gradle Managed Devices mean instrumented suites no longer need a
  hand-attached tablet; `verifyRoborazzi` is a blocking CI gate; goldens are recorded in CI only.
  **Every suite the plan named is built.** Found five real defects, incl. `MigrationTest` never
  having passed (schema assets unwired) and PNG point-sampling in the downscaler (**fixed** via
  `ImageDecoder.setTargetSize`). Two gaps remain, both blocked not unbuilt: `LibraryScanWorker`'s SAF
  tree walk (`MANAGE_DOCUMENTS` + cross-UID hosting) and instrumented tests in CI (the emulator will
  not boot on these runners). See [[test-layer-design]].
- **Next**: Task 10 of Phase 4 — write `window-adaptivity-design.md`, run the Tab S11 verification
  matrix, flip the phase markers (see [[window-adaptivity-plan]]) — then the Phase 5 remainder below.
  Known gap carried forward: arrow-key grid traversal in the page grid, where focus lands on the
  wrapping `Column` rather than a cell. **Device debt is the largest it has been in a while**: the
  whole 2026-08-08 settings block (both passes), the SAF-grant-recovery flow and the reader
  volume-switch fixes are all unverified on hardware. A single Tab S11 session could clear all three
  at once, and it pairs naturally with Task 10's verification matrix.
  Design docs for both settings passes are now written — see [[settings-truth-design]] and
  [[settings-language-design]] — but neither pass has been seen on a device, same gap as above.
- **After Phase 4**: rest of Phase 5 — breadth & power features. **Read [[phase5-remainder-plan]],
  not the four original sub-plans**: it re-baselines 5b/5c/5d/5e against the current codebase and
  **supersedes** [[page-filters-plan]], [[library-power-plan]], [[reader-power-plan]] and
  [[spen-annotation-plan]] wherever they disagree (its §1 is a 20-row drift audit — the old plans
  assume Room v2, an `@Fts5` annotation Room does not have, `CoverRail`, `DockedSearchBar` and
  Material modals, all wrong now). Already shipped out of Phase 5: [[archive-formats-plan]] (5a,
  CBR/CB7/CBT — see [[archive-formats-design]]), [[metadata-fetch-plan]] (MangaDex auto-fetch +
  editor — see [[metadata-fetch-design]]), 5c's multi-root slice, and **§4 / 5b page filters +
  auto-crop** (2026-08-05 — see [[page-filters-design]] and the Done entry above).
  **The next unit is 5c-A Search**, which owns `MIGRATION_6_7` (`comics.writer`/`penciller`/`genre`
  + a `comics_fts` FTS4 table) — the first migration to be written since Room reached v6. Nothing
  from 5c, 5d or 5e is started.
- **⚠️ Start here for what is outstanding**: [[bug-tracking-plan]] (2026-08-09) carries the current
  open-item list — code defects, the `needs-device` block, and the settings audit's Pass 3 — plus two
  undecided questions: where outstanding work should live (GitHub Issues vs an in-repo backlog) and
  whether in-app bug reporting folds into [[crash-visibility-plan]]. It also records what was
  *verified* on 2026-08-09 so it is not re-investigated (modal anchoring is **not** broken). Its first
  finding is that this Current Status section has drifted from the code — treat the section below as
  orientation, not as state.
- **Open plans with no implementation yet**: [[crash-visibility-plan]] (offline crash/ANR
  visibility), [[comic-identity-plan]] (content-derived `content_key` replacing URI-derived `comicHash` as the
  progress key — decided 2026-08-07 out of the recovery plan's Q1; **takes `MIGRATION_7_8`, leaving
  `6_7` to 5c-A Search**, and **blocks 5c-D restore**. The key must be derived from a page-entry
  manifest, *not* container bytes: `CbzMetadataWriter` rewrites archives in place on every write-back
  and `ConvertComicWorker` repacks on convert, so a byte-derived key would orphan progress during
  ordinary use) and [[audit-housekeeping-plan]]'s deferred `AnchoredGlassSheet` split.
  **Order: saf-grant-recovery → comic-identity → 5c-D.**
  Also open, but a backlog rather than a plan: the **settings audit's Pass 3** — N7 (promote the
  reader's direction pill to write the app default, the cheapest fix for the most-repeated annoyance),
  D3 (show the global page-filter default read-only with a Reset, *not* a picker), the Library group
  moving in and carrying health + Reconnect, a metadata write-consent toggle, a default reading mode,
  About, and the small cleanups D4/D5/N10. Each is independently valuable; several are entry points
  other plans already claim, so draw from it rather than treating it as one unit. **N1's own
  follow-on is [[comic-identity-plan]]**: eviction-on-change is the right fix for a *known* comic,
  but a content-derived key is what stops location-keyed caches going stale in the first place.

---

**📚 Remember**: This file is just the overview. Read the specific docs before starting work!
