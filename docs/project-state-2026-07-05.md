---
type: reference
tags:
  - type/reference
---

# Yatta — Project State Analysis (2026-07-05)

A full-project audit: what's complete, what's lacking, what's polishable, and the blind spots the roadmap doesn't call out. Evidence gathered from the codebase, the plan/design docs, git history, and a fresh full unit-test run in this session.

## Executive summary

**Yatta is a shipped, usable v1.** Thirteen days of work (2026-06-22 → 2026-07-05, 42 commits) produced a release-signed v1.0.2 that reads CBZ/CBR/CB7/CBT/PDF/folders with subsampled zoom, four reading modes, a designed gallery library, MangaDex metadata fetch with lossless `ComicInfo.xml` write-back, and a working release pipeline. All 275 unit tests pass (verified today). Six of nine roadmap phases are closed; Phase 5 is roughly half done.

The three biggest holes, in order of consequence:

1. **Phase 4 (window adaptivity) hasn't started** — the app is untested against rotation, split-screen, and DeX, on a device where all three happen; it also gates the drag-to-dismiss reveal fix.
2. **There is no settings screen at all** — `ui/settings/` doesn't exist, so nothing is user-configurable, and Phase 5c/5d features (per-series settings, app lock, backup) will have nowhere to live.
3. **Zero automated UI regression** — no Compose UI tests, no screenshot tests, and no push-triggered CI. The visual system is the product's #2 differentiator and is entirely hand-verified.

Also urgent but small: **24 files of finished multi-root work are sitting uncommitted** in the working tree.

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
| Uncommitted changes | 24 files (the polish-12 multi-root feature + doc updates) |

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
| 5 — Breadth & power | 5a formats ✅ · metadata-fetch ✅ · multi-root slice of 5c ✅ (uncommitted) · 5b/5c-rest/5d ⬜ · 5e optional | 🔶 ~Half done |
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

## Blind spots (things the backlog doesn't capture)

1. **No push/PR CI.** `.github/workflows/` contains only the tag-triggered `release.yml`. The Phase 0 milestone claimed "CI (build + lint + tests)" — that loop currently exists only on the dev machine. A minimal workflow (`assembleDebug` + `ktlintCheck` + `test` on push) is ~an hour of work and a permanent safety net.
2. **The visual system has no regression net.** Plan §10 explicitly calls for Roborazzi/Paparazzi screenshot tests across size classes ("the visual system is a feature"). Neither library is in the build. Every design pass so far has been verified by eye; Phase 4's window-size work multiplies the configurations to check and is the natural moment to adopt it.
3. **Test pyramid is lopsided by layer.** Engine, decode, selectors, metadata, and ViewModels are well covered (275 tests). The 10k-line UI layer has zero automated coverage, and the 3 instrumented classes (DAO, migration, CBZ writer) need a device — with no emulator available recently, they've likely not run since the schema last changed.
4. **Finished work is sitting uncommitted.** The entire multi-root feature (24 files) is in the working tree. One `git commit` away from safe; currently one bad `checkout` away from gone.
5. **No crash/ANR visibility.** Phase 6's own bullet ("local logcat or a lightweight self-hosted crash log") is unimplemented. For a sideloaded personal build, an `UncaughtExceptionHandler` writing to app-files + a log-viewer entry in the future settings screen would close it cheaply.
6. **Baseline-profile stack pinned to alpha.** `androidx.benchmark`/`baselineprofile 1.5.0-alpha06` (AGP 9 forced it). Revisit when a stable ships; alphas can break silently on AGP upgrades.
7. **Repo hygiene.** `.idea/vcs.xml` and `.obsidian/workspace.json` are tracked and churn in every session's git status — gitignore candidates.
8. **Single locale.** English-only `strings.xml`. Fine for a personal build; noted so it's a decision rather than an accident.

## Recommended sequencing

1. **Commit the multi-root work now** (it builds, tests pass); on-device verify next time a device/emulator is attached.
2. **Stand up minimal push CI** (build + ktlint + unit tests) — cheapest insurance in the project.
3. **Phase 4 — window adaptivity.** The declared next phase; unblocks polish-01; adopt Roborazzi alongside it while the size-class surfaces are being built.
4. **Settings screen** (spec as polish-13 or fold into 5c) — small, and everything after it wants a home there.
5. **5d bookmarks first among power features** — it removes the shipped-but-inert Bookmark button, the only user-visible stub in the app.
6. Then **5b page filters** (differentiator) and the **5c remainder** (collections/tags/FTS5/backup, one `v2 → v3` migration).

## What's genuinely strong (keep doing this)

- **Docs discipline**: every feature has a plan and an as-built design doc; statuses in CLAUDE.md, the master plan, and per-plan frontmatter are consistent with each other and with the code — rare, and it's what made this audit fast.
- **Pure-selector pattern** (`selectHeroContent`, `selectReadTarget`, `selectAdjacentComics`, …): UI logic that would normally be untestable lives in unit-tested pure functions.
- **Zero TODO debt and externalised strings**: the codebase carries no deferred-work markers; copy lives in resources.
- **Velocity with verification**: 42 commits in 13 days with the test suite green throughout and lossless write-back paths (`copyRawEntries`, temp-then-replace) where user files are touched.
