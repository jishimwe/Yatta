# Yatta

![Kotlin](https://img.shields.io/badge/Kotlin-2.4.10-FF6B35?style=flat-square&labelColor=0B0C0F)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-FF6B35?style=flat-square&labelColor=0B0C0F)
![minSdk](https://img.shields.io/badge/minSdk-34-FF6B35?style=flat-square&labelColor=0B0C0F)
![Status](https://img.shields.io/badge/status-personal%20project-FF6B35?style=flat-square&labelColor=0B0C0F)
![License](https://img.shields.io/badge/license-PolyForm%20Noncommercial-FF6B35?style=flat-square&labelColor=0B0C0F)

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
| Language         | Kotlin                                                       | 2.4.10                 |
| UI               | Jetpack Compose + Material 3 (Expressive) + Compose Adaptive | —                      |
| DI               | Hilt                                                         | 2.60.1                 |
| Database         | Room                                                         | 2.8.5 (schema v7)      |
| Preferences      | DataStore                                                    | 1.2.1                  |
| Background work  | WorkManager                                                  | 2.11.2                 |
| Images           | Coil 3                                                       | 3.6.3                  |
| Zoom / fidelity  | telephoto (sub-sampling image)                               | 0.19.0                 |
| Adaptive UI      | material3-adaptive                                           | 1.3.0                  |
| Color            | Palette KTX                                                  | 1.0.0                  |
| Glass UI         | Haze                                                         | 1.7.2                  |
| Navigation       | Navigation Compose                                           | 2.10.1                 |
| Tests            | JUnit 6 platform, Turbine, MockK                             | 6.1.3 / 1.2.1 / 1.14.11 |
| Screenshot tests | Robolectric + Roborazzi                                      | 4.16.1 / 1.71.0        |

Build: AGP 9.3.1, Gradle 9.5.0, compileSdk 37, min SDK 34, target SDK 36. Single app module
(`:app`), plus `:baselineprofile` for Macrobenchmark-generated baseline profiles; package-by-feature,
laid out so features can be extracted into Gradle modules later without reshuffling code — see
`docs/architecture.md`.

Full stack details, rationale, and AGP 9 compatibility notes: `docs/dependencies.md`.

## Getting started

Requires Android Studio (AGP 9 / Kotlin 2.4 bundled) and JDK 21 for Robolectric-backed tasks.
The commands below use `./gradlew` (macOS / Linux / Git Bash); on Windows PowerShell or `cmd`, use
`.\gradlew.bat` instead.

```bash
git clone https://github.com/jishimwe/Yatta.git
cd Yatta
git config core.hooksPath .githooks   # one-time: enables the ktlint pre-push hook

./gradlew assembleDebug            # build a debug APK
./gradlew test                     # unit tests
./gradlew verifyRoborazzi          # screenshot goldens (JVM, no device) — see note below
./gradlew connectedAndroidTest     # instrumented tests on an attached device
./gradlew ktlintFormat             # auto-fix formatting
```

Set `JAVA_HOME` to a JDK 21 before running tests, e.g. `export JAVA_HOME=/path/to/jdk-21` on
macOS / Linux, or `$env:JAVA_HOME = "C:\Path\To\jdk-21"` in PowerShell. You also need the Android
SDK (Android Studio installs it); if Gradle can't find it, put `sdk.dir=/path/to/Android/Sdk` in a
`local.properties` file at the repo root (it is gitignored).

> Screenshot goldens are recorded in CI only (`record-goldens.yml`, on Linux); a golden recorded
> locally will fail verification on the runner, and `verifyRoborazzi` run on Windows fails against
> the Linux-recorded goldens with sub-threshold antialiasing diffs — treat it as a CI-only gate.

No release keystore is tracked in the repo (`*.jks` is gitignored) — `release.ps1` (PowerShell) and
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

Releases are cut by tagging; the latest is **v1.0.7** (see the
[Releases page](https://github.com/jishimwe/Yatta/releases)). The ship-to-device CI/release
pipeline and window adaptivity (verified on a real Tab S11 Ultra) are complete. Phase 5 (breadth
& power features) is in progress — archive formats, metadata fetch, multi-root libraries and page
filters/auto-crop are shipped; the next unit adds real full-text search (today's search is a
substring filter). `docs/project-history.md` has the phase-by-phase breakdown of what shipped;
`docs/project-state-2026-08-19.md` is the most recent audit; outstanding work is in
[GitHub Issues](https://github.com/jishimwe/Yatta/issues).

The suite is 800+ JVM unit tests plus Roborazzi screenshot goldens, with a further ~175
instrumented tests that run on a device or Gradle Managed Device (CI does not run these yet — see
issue #77).

## License

Yatta's source is licensed under the [PolyForm Noncommercial License 1.0.0](LICENSE.md): you may
read, run, modify and share it for any noncommercial purpose; commercial use needs a separate
license from the author.

Third-party assets are used under their own licenses, included in `licenses/`:

- Bricolage Grotesque and Hanken Grotesk (SIL Open Font License)
- Phosphor Icons (MIT)
