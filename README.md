# Yatta

![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-FF6B35?style=flat-square&labelColor=0B0C0F)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF6B35?style=flat-square&labelColor=0B0C0F)
![minSdk](https://img.shields.io/badge/minSdk-34-FF6B35?style=flat-square&labelColor=0B0C0F)
![Status](https://img.shields.io/badge/status-personal%20project-FF6B35?style=flat-square&labelColor=0B0C0F)

A **local** comic reader for Android — tablet-first — built around the page: subsampled
high-fidelity zoom, a gallery-like library that themes itself off your covers, and proper
`ComicInfo.xml` metadata read/write. Reads CBZ, CBR, CB7, CBT, folders of images, and PDF. No
account, no server, no cloud sync — it reads what's already in your library folder.

> This is a personal, single-developer build targeting one device (a Samsung Galaxy Tab S11
> Ultra). It isn't on the Play Store — it's built and sideloaded via a signed APK. See
> `docs/comic-reader-android-plan.md` for the full product vision, market analysis, and phased
> roadmap.

## Why

Local comic readers on Android tend to look like file managers, and the genuinely beautiful
readers live on iOS or behind a server. Yatta's bet: rendering fidelity, cover-driven design, and
a fast library are not in tension with reading local files — most local readers just haven't tried.

## Screenshots

Real renders, not mockups — these are two of the app's own Roborazzi visual-regression goldens
(`app/src/test/screenshots/`), run against synthetic library data.

<p>
  <img src="docs/screenshots/library.png" width="49%" alt="Library home: hero carousel with a cover-derived backdrop, brand-orange resume action, and a recently-added rail" />
  <img src="docs/screenshots/series-detail.png" width="49%" alt="Series detail: the same hero treatment over a volume grid" />
</p>

## Features

- **Formats**: CBZ, folders of images, and PDF as first-class; CBR, CB7, and CBT read directly and
  can be converted to CBZ on import.
- **Fidelity-first rendering**: subsampled tile-based zoom (no full-page bitmap decode), correct
  EXIF orientation, high-quality downscaling — never nearest-neighbor.
- **Metadata that means it**: reads and writes `ComicInfo.xml`, MangaDex-backed search/match with
  a diffed review step, per-field locks so a re-fetch can't clobber a manual edit.
- **A library that looks like a gallery**: cover-art-driven palette theming, a hero carousel with
  crossfading blurred backdrops, series grouping, fast search across titles.
- **Reader that gets out of the way**: true edge-to-edge immersive mode, spread/single/webtoon
  modes that adapt to window size, drag-to-dismiss and predictive back, a page grid for fast
  navigation, page filters (grayscale/sepia/brightness/contrast/saturation/denoise/sharpen) and
  auto-crop.
- **Built for the tablet**: window-size-driven layouts (not just orientation), verified across
  portrait/landscape/split-screen on a real Tab S11 Ultra.
- **Respects your files**: reads through Storage Access Framework, detects and helps recover from
  revoked/broken folder grants, never edits an archive except when you ask it to.

## Tech stack

| Category         | Library                                                      | Version                |
|------------------|--------------------------------------------------------------|------------------------|
| Language         | Kotlin                                                       | 2.2.10                 |
| UI               | Jetpack Compose + Material 3 (Expressive) + Compose Adaptive | —                      |
| DI               | Hilt                                                         | 2.60.1                 |
| Database         | Room                                                         | 2.8.4 (schema v6)      |
| Preferences      | DataStore                                                    | 1.2.1                  |
| Background work  | WorkManager                                                  | 2.11.2                 |
| Images           | Coil 3                                                       | 3.1.0                  |
| Zoom / fidelity  | telephoto (sub-sampling image)                               | 0.19.0                 |
| Adaptive UI      | material3-adaptive                                           | 1.2.0                  |
| Color            | Palette KTX                                                  | 1.0.0                  |
| Glass UI         | Haze                                                         | 1.6.7                  |
| Navigation       | Navigation Compose                                           | 2.9.0                  |
| Tests            | JUnit 6 platform, Turbine, MockK                             | 6.1.2 / 1.2.1 / 1.14.9 |
| Screenshot tests | Robolectric + Roborazzi                                      | 4.16.1 / 1.70.0        |

Build: AGP 9.3.1, Gradle 9.5.0, compileSdk 37, min SDK 34, target SDK 36. Single app module
(`:app`), plus `:baselineprofile` for Macrobenchmark-generated baseline profiles; package-by-feature,
laid out so features can be extracted into Gradle modules later without reshuffling code — see
`docs/architecture.md`.

Full stack details, rationale, and AGP 9 compatibility notes: `docs/dependencies.md`.

## Getting started

Requires Android Studio (AGP 9 / Kotlin 2.2 bundled) and JDK 21 for Robolectric-backed tasks.

```bash
git clone https://github.com/jishimwe/Yatta.git
cd Yatta
git config core.hooksPath .githooks   # one-time: enables the ktlint pre-push hook

.\gradlew.bat assembleDebug            # build a debug APK
.\gradlew.bat test                     # unit tests
.\gradlew.bat verifyRoborazzi          # screenshot goldens (JVM, no device)
.\gradlew.bat connectedAndroidTest     # instrumented tests on an attached device
.\gradlew.bat ktlintFormat             # auto-fix formatting
```

> Robolectric needs JDK 21 — if your machine default is newer, point `JAVA_HOME` at Android
> Studio's bundled JBR before running `test` or `verifyRoborazzi`. Screenshot goldens are recorded
> in CI only (`record-goldens.yml`); a golden recorded locally will fail verification on the
> runner.

No release keystore is tracked in the repo (`*.jks` is gitignored) — `release.ps1` and
`release.yml` expect one supplied via env vars (`RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`,
`RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`), set locally or by CI secrets. `assembleDebug` and the
test/lint tasks above don't need it.

## Project structure

```
app/src/main/java/com/jpishimwe/yatta/
├── ui/            # Screens, composables, ViewModels (library, reader, comic/series sheets, settings, navigation)
├── reader/        # Reader engine — ComicSource, per-format sources, off-thread decode/subsample/prefetch
├── data/          # Repositories, Room, DataStore, SAF scanning
├── domain/        # Models + use-cases, platform-agnostic
├── model/         # Data classes (Comic, Series, Page, ReadProgress, ...)
└── di/            # Hilt modules
```

Every format (CBZ, folder, PDF, CBR, CB7, CBT) implements one `ComicSource` interface; the reader
UI never knows which one it's using.

## Documentation

Working docs live in `docs/` and are written as an Obsidian vault (`docs/Home.md` is the entry
point). Start with `CLAUDE.md` at the repo root for the quick-reference index, or go straight to:

- `docs/comic-reader-android-plan.md` — the product plan: vision, market analysis, phased roadmap
- `docs/architecture.md` — MVVM + reader-engine pattern
- `docs/dependencies.md` — tech stack and compatibility notes
- `docs/style-guide.md` / `docs/coding-guidelines.md` — coding conventions
- `docs/process.md` — implementation workflow for new features, and how outstanding work is tracked
- `docs/project-history.md` — what has shipped, phase by phase

## Status

Phase 6 (ship-to-device CI/release pipeline) is complete, proven end-to-end through a real signed
release. Phase 4 (window adaptivity) is implementation-complete and device-verified on a real Tab
S11 Ultra, with one task left open (a design-doc write-up and a final verification pass). Phase 5
(breadth & power features) is in progress — archive formats, metadata fetch, and page filters/
auto-crop are shipped; the next unit adds real full-text search (today's search is a substring
filter). `docs/project-history.md` has the phase-by-phase breakdown of what shipped;
`docs/project-state-2026-08-10.md` is the most recent audit; outstanding work is in
[GitHub Issues](https://github.com/jishimwe/Yatta/issues).

## License

This is a personal project without a declared open-source license for the app's own source.
Third-party assets are used under their own licenses, included in `licenses/`:

- Bricolage Grotesque and Hanken Grotesk (SIL Open Font License)
- Phosphor Icons (MIT)