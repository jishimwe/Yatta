---
type: reference
tags:
  - type/reference
---

# Yatta — Project State Analysis (2026-07-05)

> **Superseded 2026-07-18** by [[project-state-2026-07-18]], the second full review pass. That doc carries a scorecard against this one's recommendations — headline outcomes: push CI ✅ shipped (and immediately caught a release-breaking push), the VolumeMatcher "1 of 27" scare resolved as **not-a-bug** (licensed-stripped MangaDex aggregates, now test-locked), the dead code below **still not deleted** (third flagging), settings/Roborazzi/GMD/crash-visibility still open, and device-verification debt promoted to the #1 risk (cleared later that same day — the device pass happened and **v1.0.4** became the pipeline's first end-to-end green release; see the new doc's Addendum 2). The competition audit in this file remains the reference copy — the new pass records only deltas against it.

A full-project audit: what's complete, what's lacking, what's polishable, and the blind spots the roadmap doesn't call out — plus a competition audit and the amelioration paths that fall out of both. Evidence gathered from the codebase, the plan/design docs, git history, and a fresh full unit-test run in this session.

## Executive summary

**Yatta is a shipped, usable v1.** Thirteen days of work (2026-06-22 → 2026-07-05, 42 commits) produced a release-signed v1.0.2 that reads CBZ/CBR/CB7/CBT/PDF/folders with subsampled zoom, four reading modes, a designed gallery library, MangaDex metadata fetch with lossless `ComicInfo.xml` write-back, and a working release pipeline. All 275 unit tests pass (verified today). Six of nine roadmap phases are closed; Phase 5 is roughly half done.

The three biggest holes, in order of consequence:

1. **Phase 4 (window adaptivity) hasn't started** — the app is untested against rotation, split-screen, and DeX, on a device where all three happen; it also gates the drag-to-dismiss reveal fix.
2. **There is no settings screen at all** — `ui/settings/` doesn't exist, so nothing is user-configurable, and Phase 5c/5d features (per-series settings, app lock, backup) will have nowhere to live.
3. **Zero automated UI regression** — no Compose UI tests, no screenshot tests, and no push-triggered CI. The visual system is the product's #2 differentiator and is entirely hand-verified.

Also urgent but small: **24 files of finished multi-root work are sitting uncommitted** in the working tree. *(Resolved 2026-07-06 — committed as `6542844`; see the addendum at the end.)*

## Headline numbers

| Metric | Value |
|---|---|
| Version | v1.0.2 (versionCode 3), release pipeline live |
| Commits | 42 over 13 days (peak 7/day, ~3.2/day average) |
| Production code | 144 Kotlin files, 16,635 lines |
| Test code | 36 unit-test files, 5,236 lines (31% of main) + 3 instrumented classes |
| Unit tests | **275 passing, 0 failing** (run 2026-07-05) |
| Docs | 55 markdown files; 33 feature plans (24 implemented/complete, 9 open) |
| TODO/FIXME in source | **0** |
| Hardcoded UI strings | 149 externalised; only 3 literals remain, all in `@Preview` code |
| Uncommitted changes | 24 files (the polish-12 multi-root feature + doc updates) — *committed 2026-07-05 evening as `6542844`, see addendum* |

Code distribution: UI layer ≈ 10,073 lines (61%) — reader UI 3,944, library UI 2,531, design system 1,728, metadata UI 1,263, theme/nav 607; data layer 3,277; reader engine 2,599; models/DI/app 686.

## Phase-by-phase completion

| Phase | Scope | Status |
|---|---|---|
| 0 — Foundations | Repo, Hilt/Room/DataStore/Coil, theming, navigation | ✅ Complete |
| 1 — Reader engine | `ComicSource` (Zip/Folder/Pdf), decode pipeline, 4 reading modes, LTR/RTL, resume | ✅ Complete |
| 2 — Library & metadata | SAF scan worker, Room library, series grouping, `ComicInfo.xml` read | ✅ Complete |
| 3 — Design & motion | Brand type/palette, tokens, shared-element transitions, glass chrome, a11y | ✅ Complete |
| 3.5 — Design language & immersion | HeroCarousel, edge-to-edge melt, boundary over-pull, page selector (+ gestures, tracker, thumbnails v2 follow-ons) | ✅ Complete |
| 4 — Window adaptivity | Spread-by-window-width, `ListDetailPaneScaffold`, keyboard nav, resize survival | ⬜ **Next — not started** |
| 5 — Breadth & power | 5a formats ✅ · metadata-fetch ✅ · multi-root slice of 5c ✅ (committed `6542844`) · 5b/5c-rest/5d ⬜ · 5e optional | 🔶 ~Half done |
| 6 — Ship to device | Release signing, R8, baseline-profile module, tag-triggered CI | ✅ Code complete (user-side runbook steps open) |
| 7 — Connectivity | OPDS, Kavita/Komga, sync | ⬜ Optional, post-1.0 |

Polish backlog (§12 of the plan): **12 of 19 items shipped.** Open: drag-to-dismiss reveal (gated on Phase 4), series-card cover selection ([[polish-02-series-card-cover-plan]]), hero height ([[polish-07-hero-height-plan]]), string-externalisation audit ([[polish-09-string-externalisation-plan]]), plus three unspecced items — button uniformization, colour/legibility clarity pass, and the settings screen.

## What's lacking (functional gaps, ranked)

1. **Window adaptivity (Phase 4).** The single declared next phase. Rotation, split-screen, and DeX are real configurations on the Tab S11 today; spreads don't collapse by window width, the library still pushes a nav route instead of a `ListDetailPaneScaffold` two-pane, there is no keyboard navigation, and resize survival is unverified. See [[window-adaptivity-plan]].
2. **Settings screen.** The `ui/settings/` package does not exist. No grid density, no default reading direction, no theming toggle — and upcoming features (per-series settings, app lock, backup/restore) all assume a settings surface. Unspecced; smallest of the big rocks.
3. **Reader power features (5d).** Bookmarks are the sharpest edge: the reader's long-press sheet **ships a visible Bookmark action that is a stub** — a user-facing button that does nothing. Also missing: volume-key paging, incognito reading, app lock. See [[reader-power-plan]].
4. **Library power remainder (5c).** Collections, tags, FTS5 full-text search (current search is basic), series metadata overrides, per-series settings, duplicate detection, backup/restore — all pending behind Room `v2 → v3`. See [[library-power-plan]].
5. **Page filters (5b).** Grayscale/sepia/brightness/contrast/saturation, denoise/sharpen, auto-crop. This is a headline differentiator vs Panels (iOS) and is untouched. See [[page-filters-plan]].
6. **Verification debt.** Multi-root (polish-12) shipped without on-device verification (no emulator available that session). Phase 6's user-side runbook remains: keystore generation, GitHub secrets, first on-device baseline-profile generation + release smoke test. See [[ship-to-device-design]].
7. **Optional lanes.** S Pen annotation ([[spen-annotation-plan]]) and connectivity (Phase 7) — deliberately parked; no action needed.

## What's polishable

**Specced, ready to pick up:**
- **Series card cover** — show first tome's or in-progress volume's cover ([[polish-02-series-card-cover-plan]]).
- **Hero height** — evaluate a taller home hero on device ([[polish-07-hero-height-plan]]).
- **String audit** — near-done in practice (only preview literals remain); close out [[polish-09-string-externalisation-plan]] and mark it.
- **Drag-to-dismiss reveal** — black void behind the receding page; blocked until Phase 4's navigation rework ([[polish-01-drag-to-dismiss-reveal-plan]]).

**Flagged but unspecced (2026-07-01 batch):**
- **Button uniformization** across library/series/reader chrome.
- **Clarity/contrast pass** against cover-driven theming (overlay titles, badges, hero backdrops).
- **Settings screen** (also counted as a functional gap above).

**Known fidelity deltas (accepted, documented, worth revisiting):**
- PDF renders via stock `PdfRenderer`, not PDFium — upgrade path behind the `PdfDocumentRenderer` seam if profiling shows softness.
- EXIF-orientation display transform deferred (telephoto tiling doesn't auto-orient).
- RAR5 unsupported (clear error + convert-to-CBZ mitigation exists).
- Webtoon detection is heuristic until ComicInfo v2.1's `ReadingDirection` lands.

**Code shape:** 13 files exceed the project's own 300-line rule — `PageTracker.kt` (756), `HeroCarousel.kt` (606), `LibraryScreenContent.kt` (596), `SeriesDetailScreenContent.kt` (591), `LibraryScanWorker.kt` (429) top the list. Not urgent, but the rule is in CLAUDE.md and the drift is one-directional.

## Excess & dead code (follow-up audit, same day)

A full cross-reference of every top-level declaration against its usages, plus member-level checks on DAOs, repositories, string resources, and dependencies. The codebase is exceptionally clean for its size — what little exists is mostly fallout from the multi-root refactor (uncommitted at audit time; since committed — see addendum):

- **Three dead `LibraryRepository` methods** — `searchSeries(libraryId, …)`, `getContinueReading(libraryId, …)`, `getRecentlyAdded(libraryId, …)`. The old single-root variants; multi-root replaced their call sites with the union queries but left the originals behind.
- **Three transitively dead DAO queries** they wrap — `SeriesDao.searchSeriesWithStats(libraryId, …)`, `ComicDao.getInProgressComics`, `ComicDao.getRecentlyAddedComics`. Only called by the dead methods above.
- **`ReaderBlack`** (`ui/theme/Color.kt`) — the "OLED reader background" constant is never referenced.
- **~20 orphaned string resources** — leftovers from superseded iterations: the pre-library home screen (`home_open_*`), titles replaced by `ComicDisplayName` (`series_volume_format`, `series_issue_count`, `comic_untitled_fallback`, …), reworked metadata-match copy, and a few badge/converter strings. Confirm with Android Lint's UnusedResources before deleting; fold into [[polish-09-string-externalisation-plan]]'s audit.
- **Unused androidTest dependencies** — `espresso-core` and `compose-ui-test-junit4` in the app module have zero usages (the three instrumented classes use `androidx.test.ext.junit` + `room-testing`). Removable; the baselineprofile module's own espresso declaration stays.
- **Pre-staged, not excess** — `material3-adaptive-layout` / `-navigation` are unused today but are exactly where Phase 4's `ListDetailPaneScaffold` lives; leave them.
- **One smell** — `HeroCarousel.kt` carries a `@Suppress("UNUSED_PARAMETER") kind: HeroKind` on a private function (the enum itself is well used).

Everything else came back clean: all 261 top-level declarations otherwise resolve to real usages (discounting Hilt modules and manifest entry points), every other DAO/repository/store method is live, and both fonts, both drawables, and `kxml2` are used.

The natural cleanup moment is the multi-root commit, since that refactor is what orphaned the six dead methods. *(That moment has passed — `6542844` landed without the cleanup; it's now a standalone task, see addendum.)*

## Blind spots (things the backlog doesn't capture)

1. **No push/PR CI.** `.github/workflows/` contains only the tag-triggered `release.yml`. The Phase 0 milestone claimed "CI (build + lint + tests)" — that loop currently exists only on the dev machine. A minimal workflow (`assembleDebug` + `ktlintCheck` + `test` on push) is ~an hour of work and a permanent safety net.
2. **The visual system has no regression net.** Plan §10 explicitly calls for Roborazzi/Paparazzi screenshot tests across size classes ("the visual system is a feature"). Neither library is in the build. Every design pass so far has been verified by eye; Phase 4's window-size work multiplies the configurations to check and is the natural moment to adopt it.
3. **Test pyramid is lopsided by layer.** Engine, decode, selectors, metadata, and ViewModels are well covered (275 tests). The 10k-line UI layer has zero automated coverage, and the 3 instrumented classes (DAO, migration, CBZ writer) need a device — with no emulator available recently, they've likely not run since the schema last changed.
4. **Finished work is sitting uncommitted.** The entire multi-root feature (24 files) is in the working tree. One `git commit` away from safe; currently one bad `checkout` away from gone. *(Resolved — committed as `6542844`.)*
5. **No crash/ANR visibility.** Phase 6's own bullet ("local logcat or a lightweight self-hosted crash log") is unimplemented. For a sideloaded personal build, an `UncaughtExceptionHandler` writing to app-files + a log-viewer entry in the future settings screen would close it cheaply.
6. **Baseline-profile stack pinned to alpha.** `androidx.benchmark`/`baselineprofile 1.5.0-alpha06` (AGP 9 forced it). Revisit when a stable ships; alphas can break silently on AGP upgrades.
7. **Repo hygiene.** `.idea/vcs.xml` and `.obsidian/workspace.json` are tracked and churn in every session's git status — gitignore candidates.
8. **Single locale.** English-only `strings.xml`. Fine for a personal build; noted so it's a decision rather than an accident.

## Competition audit (mid-2026)

Plan §2 mapped the field at project start; this re-checks it against the shipped v1.0.2 — what each competitor still does better, and what's worth stealing. The §2 thesis holds: **local + beautiful + tablet-first on Android is still an open lane.** Nobody in the table below combines all three.

| Competitor | Platform / distribution | Strong at | Weak at | Steal-worthy |
|---|---|---|---|---|
| **Mihon** (ex-Tachiyomi; forks TachiyomiSY, Komikku; plus the independent Kotatsu) | Android, FOSS APK off-Play | The reading-feel benchmark on Android: per-series reader settings, colour filters, volume-key paging, tracker sync, versioned backup/restore | Local files are second-class (chapter-folder conventions, no `ComicInfo.xml` write-back); utilitarian UI; off-store distribution under a legal shadow | Per-series reader settings; its colour-filter set as the 5b floor; volume-key paging; backup as a versioned, documented format |
| **Perfect Viewer** | Android, Play Store | Format breadth (adds EPUB/LZH); the deepest image-processing options in the field (sharpen, gamma, dithering); battle-tested robustness | The canonical dated file-manager UI; phone layout stretched onto tablets; thin metadata | The *depth* of its image-quality controls as the power-user bar for 5b — repackaged so they're discoverable |
| **CDisplayEx** | Android, Play Store | Fast and light; good scaling-quality reputation; border crop | Stagnant; dated UI; weak library/series model | Its perceived-speed obsession; border-crop (already in the 5b spec) |
| **Kuro Reader** | Android, Play Store | Covers CBZ/CBR/CBT/CB7/PDF with a cleaner look than the old guard | Small team; thin metadata and library model | Little — mostly confirms format breadth is now table stakes (we match it) |
| **Seeneva** | Android, F-Droid FOSS | On-device ML speech-balloon and panel detection | Limited CBR support, slow development, bare library | Proof that on-device panel detection is feasible — the input for any future guided-reading lane |
| **Panels** | iOS/iPadOS/Mac only | The design bar: gallery library, reading presets, page-filter suite (denoise / sharpen / de-moiré / crop borders), OPDS, iCloud sync, app lock/incognito, ML "Panels View" guided reading (still experimental) | Not on Android — a bar, not a competitor; filters paywalled | The filter suite is the 5b spec nearly verbatim; **presets** as the packaging; lock/incognito UX; note that even Panels ships guided view as experimental |
| **YACReader** (+ Android companion app) | Desktop server + mobile client | ComicVine metadata scraping; server/client pairing | The Android app is a companion, weak standalone | **ComicVine as a second metadata source** — see the ranked list below |
| **Komga / Kavita** | Self-hosted servers | Library management at scale: reading lists (CBL import), query-based smart filters, duplicate detection, bulk metadata editing, OPDS | Requires running a server; their Android client story is weak | Query-based smart collections and reading lists as the shape for 5c; duplicate-detection UX; the Phase 7 target APIs |
| **ComicRack** | Windows + Android, **dead** | Origin of `ComicInfo.xml`; smart lists; once the category king | Abandoned — the category's cautionary tale | Smart lists (query-driven collections); the meta-lesson that *maintenance is a feature* |

(The Play-Store long tail — ComicScreen, Astonishing Comic Reader, Comicat, etc. — adds nothing beyond these rows: serviceable viewers, no direction.)

### Capability matrix — where Yatta stands today (v1.0.2)

✓ = solid · ± = partial/limited · ✗ = absent. Yatta's column is as shipped, not as planned; arrows point at the phase that closes each gap.

| Capability | **Yatta v1.0.2** | Mihon | Perfect Viewer | Panels (iOS) | Komga/Kavita |
|---|---|---|---|---|---|
| Local-first, no server needed | ✓ | ✓ | ✓ | ✓ | ✗ |
| Format breadth (CBZ/CBR/CB7/CBT/PDF) | ✓ (RAR5 via convert) | ± (local source is folder-oriented) | ✓ (adds EPUB/LZH) | ± | ✓ (server-side) |
| `ComicInfo.xml` read | ✓ | ± (local source only) | ± | ± | ✓ |
| Lossless `ComicInfo.xml` **write-back** | **✓ (alone in the field)** | ✗ | ✗ | ✗ | ✗ (DB-only edits) |
| Metadata auto-fetch | ± (MangaDex only) | ± (source sites + trackers) | ✗ | ✗ | ± (via companions: Komf, Kavita+) |
| Subsampled high-fidelity zoom | ✓ | ✓ | ± | ✓ | n/a (client-dependent) |
| Page filters (denoise/sharpen/crop) | ✗ → 5b | ± (colour only) | ✓ (deep, buried) | ✓ (paywalled) | ✗ |
| Per-series reader settings | ✗ → 5c/5d | ✓ | ✗ | ± (presets) | ± |
| Tablet-first modern design | ✓ | ± | ✗ | ✓ | ± (web UI) |
| Guided panel-by-panel | ✗ | ✗ | ✗ | ± (experimental) | ✗ |
| Backup/restore | ✗ → 5c | ✓ | ± | ✓ (iCloud) | ✓ |
| App lock / incognito | ✗ → 5d | ✓ | ✗ | ✓ | n/a |

The matrix reads honestly in both directions: Yatta already owns a column nobody else has — the fidelity + design + lossless-metadata combination — while the cluster of ✗s in the power rows (filters, per-series settings, backup, lock) is exactly the 5b–5d backlog. The audit and the roadmap agree about what's missing; nothing here demands a re-plan.

### What we can learn / steal, ranked

1. **A second `MetadataProvider`: ComicVine** (from YACReader). The sharpest concrete gap the audit exposes: our metadata fetch is MangaDex-only, so **western/BD libraries get nothing from auto-fetch today**. The `MetadataProvider` interface is already the seam; a ComicVine implementation (free API key, well-documented) slots in without touching the match UI or write-back pipeline.
2. **Filters ship as presets, not sliders** (from Panels). Panels' quartet — denoise, sharpen, de-moiré, crop borders — is [[page-filters-plan]] nearly verbatim, which validates 5b as the differentiator bet. The lesson is the packaging: named presets (e.g. "Newsprint rescue", "Webtoon crisp") with per-series memory, not ten sliders in a drawer. Perfect Viewer proves the demand; Panels proves the presentation.
3. **Per-series reader settings** (from Mihon). Direction, mode, and filters remembered per series is what makes a power reader feel personal. Already implied by 5c's series overrides + 5d — treat it as one feature, not two.
4. **Collections should be queries, not lists** (from Komga/Kavita/ComicRack). When 5c's collections land, build them as saved queries (smart lists) with manual pinning as the special case — retrofitting smartness onto static lists later is much harder than the reverse.
5. **Volume-key paging, app lock, incognito are table stakes** for the power segment (Mihon and Panels both have all three). Already in [[reader-power-plan]] — confirmed, not new.
6. **Guided panel-by-panel reading is the open frontier.** Nobody on Android does it well; Panels still labels theirs experimental after years; Seeneva proves on-device detection is feasible. Wrong to roadmap now, right to keep as a named post-1.0 exploration lane — it's the one feature that would leapfrog rather than match.
7. **Maintenance is a feature.** Tachiyomi's shutdown and ComicRack's death made trust the category's scarcest currency. The release pipeline, versioned changelogs, and docs discipline we already have *are* a differentiator — keep the cadence visible.

## Suggestions & amelioration paths

The near-term order in the next section stands; this is the wider map — for each area, the path from current state to better, with the trigger that should fire it.

**Immediate (days, mostly one-liners):**
- **Hide the Bookmark action** in the page-actions sheet until 5d implements it — a one-line change that removes the only user-facing button that does nothing. (5d then restores it for real.)
- **Delete the orphaned multi-root code** — the multi-root commit (`6542844`) landed without the cleanup, so the six dead methods + `ReaderBlack` are now a standalone one-commit task — and **stand up push CI** (sequencing item 2).
- **`.gitignore`** `.idea/vcs.xml` and `.obsidian/workspace.json` — ends the permanent git-status churn.

**Structural (weeks, pair with Phase 4):**
- **Settings screen skeleton** — spec as polish-13 before Phase 4 finishes. Seed contents: default reading direction, library grid density, theme override, Manage Libraries entry (exists, needs a home), open-source licences. Everything later — filter presets, per-series overrides, app lock, crash-log viewer — assumes this surface exists.
- **Roborazzi with Phase 4**, as blind-spot 2 argues: adopt screenshot tests while the size-class surfaces are being built, not after.
- **Gradle Managed Devices** for the three instrumented classes (DAO, migration, CBZ writer) — GMD runs them on a headless emulator in CI, closing the "probably not run since the schema changed" hole without ever attaching a device.
- **Crash visibility**: an `UncaughtExceptionHandler` writing a ring buffer of crash logs to app files, surfaced through a log-viewer row in the new settings screen. Closes Phase 6's open bullet for roughly a day of work.

**Product (from the competition audit):**
- **ComicVine `MetadataProvider`** — the ranked list's #1; natural follow-on the next time metadata work opens.
- **Reading presets** (mode + direction + filters as named bundles) — cheap once 5b and the settings screen both exist; the Panels-grade packaging move.
- **Smart collections** — shape 5c's collections as saved queries from day one (ranked list #4).
- **Guided reading** — a named post-1.0 exploration lane; revisit after 5b, when the decode pipeline already produces the bitmaps a detector would consume.

**Fidelity (accepted deltas — each gets a trigger, not a date):**
- **PDFium swap** behind the `PdfDocumentRenderer` seam — trigger: profiling shows softness on BD/scanned PDFs.
- **EXIF orientation transform** — trigger: the first real library of rotated camera-scan folders.
- **RAR5** — convert-to-CBZ mitigation stays; escalate to a native unrar only if RAR5 files show up in practice.
- **Webtoon detection** — adopt ComicInfo v2.1 `ReadingDirection` the release it stabilises; the heuristic is interim by design.

**Code health:**
- **The 300-line rule needs a decision, not drift**: 13 files over, top offenders ~2× the limit. Either split screen-content files opportunistically when touched and add a CI warning (detekt `TooLongFile` or similar), or consciously amend the rule for `*ScreenContent`/component files — both fine; unenforced rules cost credibility.
- **Baseline-profile alpha pin** — check for a stable `androidx.benchmark`/`baselineprofile` on every AGP bump; alphas break silently.
- **Repeat the dead-code audit at each large refactor commit** — this session's cross-reference method is cheap to rerun and the multi-root refactor shows exactly when orphans appear.

## Recommended sequencing

1. **Commit the multi-root work now** (it builds, tests pass) — deleting the six dead repo/DAO methods it orphaned as part of the same commit; on-device verify next time a device/emulator is attached. *(Half-done as of 2026-07-06: the commit landed as `6542844`, but the dead-code deletion did not ride along — it's now a standalone task; see addendum.)*
2. **Stand up minimal push CI** (build + ktlint + unit tests) — cheapest insurance in the project.
3. **Phase 4 — window adaptivity.** The declared next phase; unblocks polish-01; adopt Roborazzi alongside it while the size-class surfaces are being built.
4. **Settings screen** (spec as polish-13 or fold into 5c) — small, and everything after it wants a home there.
5. **5d bookmarks first among power features** — it removes the shipped-but-inert Bookmark button, the only user-visible stub in the app.
6. Then **5b page filters** (differentiator) and the **5c remainder** (collections/tags/FTS5/backup, one `v2 → v3` migration).
7. **ComicVine as a second `MetadataProvider`** the next time metadata work opens — the top steal from the competition audit; until then auto-fetch does nothing for western/BD libraries.

## What's genuinely strong (keep doing this)

- **Docs discipline**: every feature has a plan and an as-built design doc; statuses in CLAUDE.md, the master plan, and per-plan frontmatter are consistent with each other and with the code — rare, and it's what made this audit fast.
- **Pure-selector pattern** (`selectHeroContent`, `selectReadTarget`, `selectAdjacentComics`, …): UI logic that would normally be untestable lives in unit-tested pure functions.
- **Zero TODO debt and externalised strings**: the codebase carries no deferred-work markers; copy lives in resources.
- **Velocity with verification**: 42 commits in 13 days with the test suite green throughout and lossless write-back paths (`copyRawEntries`, temp-then-replace) where user files are touched.

## Addendum — verification pass, 2026-07-06

Re-checked against the repo one day after the audit was written:

- **The multi-root work is committed** — `6542844 feat(library): implement multiple library roots and unified flat grid`, 2026-07-05 16:56, after this audit's snapshot. The "24 files uncommitted" callout, blind-spot 4, and sequencing item 1's commit half are resolved; total commits now 43. The working tree is clean apart from this doc and the usual `.idea`/`.obsidian` churn (which remains a gitignore candidate).
- **The dead-code cleanup did *not* ride along.** Verified still present with zero call sites: the three `LibraryRepository` single-root methods, `SeriesDao.searchSeriesWithStats(libraryId, …)`, `ComicDao.getInProgressComics`, `ComicDao.getRecentlyAddedComics`, and `ReaderBlack`. The deletion is now a standalone task — pair it with the orphaned-strings audit in [[polish-09-string-externalisation-plan]].
- **Still open from the original list**: on-device verification of multi-root, push CI, the Bookmark stub, and everything in the amelioration sections above.
