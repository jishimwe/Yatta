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
- **Language**: Kotlin 2.4.10 (bundled by AGP 9)
- **UI**: Jetpack Compose + Material 3 (Expressive) + Compose Adaptive
- **Architecture**: MVVM, single Activity, package-by-feature
- **Build**: AGP 9.3.1, Gradle 9.5.0, compileSdk 37, Kotlin DSL, Gradle wrapper

## Core Tech Stack

| Category        | Library                            | Version    |
|-----------------|------------------------------------|------------|
| DI              | Hilt                               | 2.60.1     |
| DB              | Room                               | 2.8.5 (schema **v7**) |
| Preferences     | DataStore (preferences)            | 1.2.1      |
| Background work | WorkManager                        | 2.11.2     |
| Images          | Coil 3                             | 3.6.3      |
| Zoom / fidelity | telephoto (sub-sampling image)     | 0.19.0     |
| Adaptive UI     | material3-adaptive                 | 1.3.0      |
| Color           | Palette KTX                        | 1.0.0      |
| Navigation      | Navigation Compose                 | 2.10.1     |
| KSP             | KSP                                | 2.3.6      |
| Tests           | JUnit 5 + Turbine + MockK          | 6.1.3 / 1.2.1 / 1.14.11 |
| Screenshots     | Robolectric + Roborazzi            | 4.16.1 / 1.71.0 |
| Glass           | Haze                               | 1.7.2      |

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

> ⚠️ **`verifyRoborazzi` is a CI-only gate — it expected-fails on Windows.** Every comparison fails
> here (60 of them in the 2026-08-10 run) against the CI-recorded Linux goldens, with uniform
> sub-threshold antialiasing diffs and nothing else passing or failing differently; the
> diff triptychs show no structural change. Never read a local Windows failure as a regression. The
> full local gate is `ktlintCheck assembleDebug testDebugUnitTest lintDebug
> compileDebugAndroidTestKotlin` — `lintDebug` and `compileDebugAndroidTestKotlin` catch different
> things and neither subsumes the other.

### Git Hooks

A tracked `pre-push` hook (`.githooks/pre-push`) runs `ktlintCheck` and `track.py check`, blocking
the push if either fails — mirrors `verify.yml`'s first check so unformatted code never leaves the
machine. It also warns (never blocks) when the pushed commits touch a `ui/**.kt` file that declares
`@Preview` or has a matching `*GoldenTest`, since goldens have no other local signal — see
`.github/workflows/master-red.yml` for the companion check that flags a red master after the fact.
One-time setup per clone:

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
├── Home.md            # Vault entry point + the feature index (every feature, by status)
├── comic-reader-android-plan.md   # The product plan (vision, market, phases)
├── process.md         # Implementation workflow + working efficiently with Claude Code
├── architecture.md    # MVVM + reader-engine pattern details
├── dependencies.md    # Tech stack & compatibility
├── style-guide.md     # Coding conventions (project-specific)
├── coding-guidelines.md # Official Android/Compose/Kotlin guidelines
├── project-history.md             # What has shipped, phase by phase (narrative, not state)
├── project-state-<YYYY-MM-DD>.md  # Point-in-time audits (07-05, 07-18, 08-10; newest is current)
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
status: planned      # planned | in-progress | implemented | superseded
tags:
  - type/plan
  - status/planned
  - feature/<feature-name>
---
```

Every **active** plan (`planned` / `in-progress`) opens with a `## Task board` — a flat `- [ ]`
checklist that is the feature's tracked state, checked off in the commit that lands each item.
`python docs/tools/track.py board` renders it; `track.py check` runs in pre-push. See
`docs/process.md` § *Tracking Outstanding Work* for the three-scale model.

`status:` is exactly four values, each with one meaning — there is deliberately **no `complete`**
(it was a synonym for `implemented`, and two words for one state is why the field drifted):

| Value | Means |
|---|---|
| `planned` | written and approved, not yet built |
| `in-progress` | partially built; some tasks remain |
| `implemented` | built and in the tree — the terminal state for a plan *and* its design doc |
| `superseded` | the code it describes was retired or the doc was re-baselined; kept as history |

A `superseded` doc keeps a `> ⚠️ **Superseded by [[x]]**` banner under its `#` heading saying what
replaced it — `track.py check` fails a doc whose banner and `status:` disagree, which is how three
plans drifted before. Don't hand-declare a status the artefacts already prove; run `track.py fix`.

**Filenames.** `<feature-name>-plan.md` and `<feature-name>-design.md` are the pair. A feature that
needs a follow-up plan or a supplementary design note adds a qualifier —
`<feature-name>-<qualifier>-plan.md` / `-design.md` (e.g. `page-thumbnails-fix-plan.md`,
`unified-controls-seed-guardrail-design.md`). Every file in `docs/features/<name>/` starts with
`<name>`; a doc that doesn't belongs in its own directory.

Cross-references inside docs:
- **`.md` files** → use `[[wikilinks]]` (filename without extension). Obsidian resolves these; Claude reads by real path.
- **Non-`.md` files** (`.kt`, `.toml`, `.kts`, etc.) → use backtick inline code (e.g., `` `app/build.gradle.kts` ``).
- **Never link a Claude memory slug** (`[[project-*]]`, `[[feedback-*]]`, `[[reference-*]]`). Those
  files live outside the vault and resolve for nobody — inline the fact as prose instead.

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

**Orientation only.** This section is not a backlog and must never become one again — it is read into
every session, so anything wrong here propagates into the work. Outstanding work lives in **GitHub
Issues** ([[bug-tracking-plan]], Decision 1).

- **Open items** → `gh issue list`. Labels: `bug`, `needs-device`, `audit-pass-3`, `polish`,
  `question`, `chore`. Issues are the single source of truth for *state*; a commit closes one
  mechanically with `Fixes #N`. Design docs stay authoritative for *narrative* — their **Known gaps**
  cite issue numbers rather than restating status.
- **What has shipped** → [[project-history]] (phases 0–6, the §12 polish backlog, the modal/motion
  waves). Narrative, not state.
- **Latest audit** → [[project-state-2026-08-19]] (build/static; issues #63–#77). It found `master`
  red two ways. The goldens are **fixed** — re-recorded in `97b9869`, CI green (#63 closed). Still
  open: **9 instrumented tests fail** in `SettingsSheetContentTest` (#76), and no CI lane runs them
  (#77), so a green CI badge does not mean the instrumented suite passes. For on-device behaviour,
  [[project-state-2026-08-10]] is still the reference — it is the pass that ran on hardware.
- **The product plan** → `docs/comic-reader-android-plan.md`.

### Where the build is

> For *live* state — which features are active, what's left in each, which issues attach — run
> `python docs/tools/track.py board`. The notes below are orientation and the decisions behind it;
> they are not a task list and must not grow into one.

- **Phase 4 (window adaptivity)** — **complete** (2026-08-13). The full Tab S11 matrix ran on device
  and [[window-adaptivity-design]] records it; three cells still want a real DeX monitor / split-screen
  session and are named there rather than left implicit. Pillar B (the list-detail scaffold) was built
  and **rejected on device evidence** — it crushed the editorial library into a narrow column beside an
  empty pane — so series detail stays a pushed route.
- **Phase 6 (ship-to-device)** — complete, proven end-to-end through the CI/release pipeline. **v1.0.7**
  is the latest release (#40 closed).
- **Phase 5** — 5a (archive formats), metadata fetch, 5c's multi-root slice, and 5b (page filters +
  auto-crop) have shipped. **Read [[phase5-remainder-plan]], not the four original sub-plans**: it
  re-baselines 5b/5c/5d/5e against the current codebase and **supersedes** [[page-filters-plan]],
  [[library-power-plan]], [[reader-power-plan]] and [[spen-annotation-plan]] wherever they disagree
  (its §1 is a 20-row drift audit — the old plans assume Room v2, an `@Fts5` annotation Room does not
  have, `CoverRail`, `DockedSearchBar` and Material modals, all wrong now).

### Next

0. **#61** (comic sheet edits silently lost when write-consent is off) claimed `MIGRATION_6_7` out of
   band — `comics.volume`/`.summary`/`.writer`/`.penciller`/`.genre`/`.publisher`/`.metadata_year`/
   `.metadata_reading_direction`/`.metadata_pending_writeback` — reusing the `writer`/`penciller`/
   `genre` names 5c-A Search already planned for that slot. Room is now at **v7**; every migration
   below is renumbered up by one from [[phase5-remainder-plan]]'s original ledger — see that plan's
   intro note and §3 for the full renumbering.
1. **5c-A Search** is the next feature unit. It owns `MIGRATION_7_8` (just the `comics_fts` FTS4
   table now — the credits columns it originally needed already exist, from #61 above). Fold #45
   (untrimmed MangaDex author names) in with it: `comics.writer` is fed from exactly that field.
2. Then [[comic-identity-plan]]: a content-derived `content_key` replacing the URI-derived `comicHash`
   as the progress key. It takes `MIGRATION_8_9` and **blocks 5c-D restore**. The key must derive from
   a page-entry manifest, *not* container bytes — `CbzMetadataWriter` rewrites archives in place on
   every write-back and `ConvertComicWorker` repacks on convert, so a byte-derived key would orphan
   progress during ordinary use.

**Order: 5c-A Search → comic-identity → 5c-D.** saf-grant-recovery is no longer a verification task
but a **fix** task: the 2026-08-13 device pass showed an unmounted volume never reaches `GrantMissing`
at all (#47), so the Reconnect flow's own checklist (#66, successor to the closed #30) is still
unexercised and needs a forced `GrantMissing` to test against.

### Open plans with no implementation yet

[[crash-visibility-plan]] (offline crash/ANR visibility — #41 folds user-initiated bug reports into
it rather than building a second store, viewer and share path), [[comic-identity-plan]], and
[[audit-housekeeping-plan]]'s deferred `AnchoredGlassSheet` split. The settings audit's **Pass 3** is
a backlog to draw from, not a unit — #32–#38.

[[bug-tracking-plan]] is **closed**: its decisions are recorded in the plan itself, and its seed
backlog is now issues #18–#41.

---

**📚 Remember**: This file is just the overview. Read the specific docs before starting work!
