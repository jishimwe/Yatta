---
type: reference
tags:
  - type/reference
---

# Dependencies & Tech Stack

Complete reference for Yatta's dependencies, versions, and compatibility requirements.

## Version Catalog

All dependencies are managed via the Gradle version catalog: `gradle/libs.versions.toml`.
**Never hardcode versions in `build.gradle.kts` files.**

## Current Tech Stack

### Core Platform

| Library               | Version | Group ID                | Notes                  |
|-----------------------|---------|-------------------------|------------------------|
| Android Gradle Plugin | 9.3.1   | com.android.tools.build | Bundles Kotlin 2.2.10; **needs Gradle 9.3.1+**, project pins 9.5.0 |
| Kotlin                | 2.2.10  | org.jetbrains.kotlin    | Bundled by AGP 9       |
| Kotlin Compose Plugin | 2.2.10  | org.jetbrains.kotlin.plugin.compose | Required alongside bundled Kotlin |
| KSP                   | 2.3.6   | com.google.devtools.ksp | **Must be 2.3.4+ for AGP 9** |

- **Min SDK**: 34 · **Target SDK**: 36 · **compileSdk**: 37 (minor API 0) · **Gradle**: 9.5.0

> **compileSdk 37 is spelled `release(37) { minorApiLevel = 0 }`, not `release(37)`.** API 37 ships
> minor-versioned, so the SDK installs it as `platforms/android-37.0` and a bare `release(37)` asks
> for the hash `android-37`, which does not exist — the build fails with *"Failed to find target with
> hash string 'android-37'"* even though the platform is installed. Same convention as 36.1.

### UI & Compose

| Library                     | Version    | Group ID                            | Notes                                |
|-----------------------------|------------|-------------------------------------|--------------------------------------|
| Compose BOM                 | 2026.09.00 | androidx.compose                    | Manages all core Compose versions    |
| Compose UI / Graphics       | BOM        | androidx.compose.ui                 |                                      |
| Compose Material 3          | BOM        | androidx.compose.material3          | Use `PrimaryTabRow`, not `TabRow`    |
| Material 3 Adaptive         | 1.3.0      | androidx.compose.material3.adaptive | `adaptive`, `-layout`, `-navigation` — tablet/phone/foldable |
| Activity Compose            | 1.13.0     | androidx.activity                   | `enableEdgeToEdge()`                 |
| Lifecycle Runtime KTX       | 2.11.0     | androidx.lifecycle                  |                                      |
| Lifecycle Runtime Compose   | 2.11.0     | androidx.lifecycle                  | `collectAsStateWithLifecycle()`      |
| Lifecycle ViewModel Compose | 2.11.0     | androidx.lifecycle                  | `hiltViewModel()` / `viewModel()`    |
| Navigation Compose          | 2.10.1     | androidx.navigation                 |                                      |

### Dependency Injection

| Library                 | Version | Group ID          | Notes                       |
|-------------------------|---------|-------------------|-----------------------------|
| Hilt                    | 2.60.1  | com.google.dagger | **Must be 2.59+ for AGP 9** (floor, not the pin)   |
| Hilt Navigation Compose | 1.4.0   | androidx.hilt     | For `hiltViewModel()`       |

### Persistence

| Library             | Version | Group ID          | Notes                          |
|---------------------|---------|-------------------|--------------------------------|
| Room Runtime / KTX  | 2.8.5   | androidx.room     |                                |
| Room Compiler       | 2.8.5   | androidx.room     | KSP only                       |
| Room Testing        | 2.8.5   | androidx.room     | In-memory DB for DAO tests     |
| DataStore Prefs     | 1.2.1   | androidx.datastore| App + per-series/comic settings|

### Background Work

| Library      | Version | Group ID      | Notes                                                   |
|--------------|---------|---------------|---------------------------------------------------------|
| WorkManager  | 2.11.2  | androidx.work | Library scan, import, thumbnail gen. Note: coroutine APIs moved from `work-runtime-ktx` into `work-runtime`; depend on `work-runtime`. Hilt `HiltWorkerFactory` wiring added in Phase 2. |

### Images & Rendering (the differentiator)

| Library                       | Version | Group ID         | Notes                                              |
|-------------------------------|---------|------------------|----------------------------------------------------|
| Coil 3                        | 3.6.3   | io.coil-kt.coil3 | **Group changed in v3** (was `io.coil-kt`)         |
| telephoto `zoomable-image-coil3` | 0.19.0 | me.saket.telephoto | Subsampled huge-image zoom; the core of fidelity |
| telephoto `sub-sampling-image`   | 0.19.0 | me.saket.telephoto | Tile-based subsampling primitive                 |
| Palette KTX                   | 1.0.0   | androidx.palette | Cover-driven theming (color extraction)            |

### Network (MangaDex client — [[metadata-fetch-design]])

| Library                       | Version | Group ID                             | Notes                                              |
|--------------------------------|---------|---------------------------------------|----------------------------------------------------|
| Kotlin Serialization plugin    | 2.2.10  | org.jetbrains.kotlin.plugin.serialization | Matches AGP-bundled Kotlin; add to `[plugins]` |
| kotlinx-serialization-json     | 1.11.0  | org.jetbrains.kotlinx                | DTOs + `MetadataWritePlan` (WorkManager cache-file handoff) |
| Retrofit                       | 3.0.0   | com.squareup.retrofit2               | Bundles OkHttp 4.12                                |
| Retrofit kotlinx converter     | 3.0.0   | com.squareup.retrofit2               | Official first-party converter (was JakeWharton's) |
| OkHttp logging interceptor     | 5.5.0   | com.squareup.okhttp3                 | `debugImplementation` only — contributed into `NetworkModule`'s `@Multibinds Set<Interceptor>` via a debug-source-set `@IntoSet` module, since `NetworkModule` itself compiles for every variant |
| Coil 3 network (OkHttp)        | 3.6.3   | io.coil-kt.coil3                     | Lets Coil load `http(s)` cover URLs (MangaDex covers); self-registers via ServiceLoader |

### Testing

| Library                  | Version | Group ID            | Notes                                               |
|--------------------------|---------|---------------------|-----------------------------------------------------|
| JUnit Jupiter API        | 6.1.3   | org.junit.jupiter   | Unit tests. **JUnit 6** since 2026-08-02 — verified with the vintage engine below |
| JUnit Jupiter Engine     | 6.1.3   | org.junit.jupiter   | `testRuntimeOnly`                                   |
| JUnit Platform Launcher  | —       | org.junit.platform  | **Required** for JUnit 5 to discover tests          |
| Turbine                  | 1.2.1   | app.cash.turbine    | Flow/StateFlow testing                              |
| MockK                    | 1.14.11 | io.mockk            | Mocking classes with Android deps                   |
| Coroutines Test          | 1.10.2  | org.jetbrains.kotlinx | `runTest`, test dispatchers                        |
| AndroidX JUnit / Espresso| 1.3.0 / 3.7.0 | androidx.test | Instrumented tests only                             |
| Compose UI Test JUnit4   | BOM     | androidx.compose.ui | `createAndroidComposeRule`                          |
| AndroidX Test Runner     | 1.7.0   | androidx.test        | Base for `HiltTestRunner : AndroidJUnitRunner`, set as `testInstrumentationRunner` |
| AndroidX Test Orchestrator | 1.6.1 | androidx.test        | `androidTestUtil` only; paired with `testOptions.execution = "ANDROIDX_TEST_ORCHESTRATOR"` and `clearPackageData` for per-test process isolation |
| Hilt Android Testing     | reuses `hilt = "2.60.1"` | com.google.dagger | `@HiltAndroidTest` / `@UninstallModules` in instrumented suites; needs `kspAndroidTest(libs.hilt.android.compiler)` too |
| WorkManager Testing      | reuses `work = "2.11.2"` | androidx.work   | `TestListenableWorkerBuilder` — the only supported way to exercise a Worker under `HiltTestApplication`, see `HiltTestRunner`'s KDoc |
| Robolectric              | 4.16.1  | org.robolectric      | JVM screenshot testing (test-layer plan Layer 0b/5). 4.16 adds SDK 36 support and **requires JDK 21** — see the JDK 21 note below |
| Roborazzi                | 1.70.0  | io.github.takahirom.roborazzi | Plugin (`[plugins]`) + `roborazzi`, `roborazzi-compose`, `roborazzi-junit-rule`, `roborazzi-compose-preview-scanner-support`; supports AGP 9 as of PR #782 (merged 2026-01-07) |
| ComposablePreviewScanner | 0.9.1   | io.github.sergio-sastre.ComposablePreviewScanner | `android` artifact; backs `roborazzi { generateComposePreviewRobolectricTests { ... } }` |
| JUnit 4                  | 4.13.2  | junit                | Robolectric/Roborazzi tests are `@RunWith(RobolectricTestRunner::class)` (JUnit 4), not JUnit 5 |
| JUnit Vintage Engine     | reuses `junit5 = "6.1.3"` | org.junit.vintage | Lets the JUnit 4 Robolectric tests run under the same `unitTests.all { it.useJUnitPlatform() }` as the rest of the suite. Confirmed still working after the JUnit 5 → 6 bump: all 8 Roborazzi/Robolectric classes execute |
| ExifInterface             | 1.4.2   | androidx.exifinterface | `androidTestImplementation` only — writes genuine EXIF orientation into a real JPEG for `ExifOrientationReaderAndroidTest`. Bumped 2026-09-23: the transitive constraint that forced `strictly 1.4.1` moved to 1.4.2 once other androidx libs (compose-bom/lifecycle/navigation/room, #75) landed — see the gotcha below, now historical |

### Code Quality

| Library                | Version | Group ID                      | Notes                          |
|------------------------|---------|-------------------------------|--------------------------------|
| ktlint (Gradle plugin) | 14.2.0  | org.jlleitschuh.gradle.ktlint | `ktlintFormat` / `ktlintCheck` |
| Detekt 2.0 (Gradle plugin) | 2.0.0-alpha.7 | dev.detekt | Static analysis & complexity gate (`:app:detekt`), baselined in `config/detekt/baseline.xml`; keep in lockstep with `compose-rules` for Kotlin 2.4.10 |
| Compose Rules (Detekt) | 0.6.10  | io.nlopez.compose.rules       | `detektPlugins` Compose-specific correctness rules (`Compose:` ruleset in `config/detekt/detekt.yml`) |
| Konsist                | 0.18.1  | com.lemonappdev               | `testImplementation` architecture fitness functions (`YattaArchitectureTest`, JUnit 5) |
| Kover (Gradle plugin)  | 0.9.11  | org.jetbrains.kotlinx.kover   | Coverage blind-spot reports (`:app:koverLog` / `:app:koverHtmlReport`) |
| LeakCanary             | 2.14    | com.squareup.leakcanary       | `debugImplementation` only — automatic runtime memory leak detection (Activities/ViewModels/bitmaps) |

### Release / Baseline Profile (Phase 6 — [[ship-to-device-design]])

| Library                       | Version       | Group ID                  | Notes                                                          |
|--------------------------------|---------------|-----------------------------|-------------------------------------------------------------------|
| Baseline Profile Gradle plugin | 1.5.0         | androidx.baselineprofile  | Stable as of 2026-09; supports AGP 9, see below                   |
| Macrobenchmark                 | 1.5.0         | androidx.benchmark        | `benchmark-macro-junit4`, used by `:baselineprofile`'s `BaselineProfileGenerator`. Kept in lockstep with the plugin version above (#83) |
| Profile Installer              | 1.4.1         | androidx.profileinstaller | Stable; applies the bundled profile on first run on a sideloaded install |
| UiAutomator                    | 2.4.0         | androidx.test.uiautomator | Drives the Macrobenchmark UI journey via `By.res()` / `UiDevice`  |

## Format / Decode Libraries — added when their phase arrives

These are **not in the catalog yet**. They slot in behind the `ComicSource` interface so the rest of
the app is untouched. Verify exact versions via web search when adding them.

| Library            | For        | Phase | Notes                                                                 |
|--------------------|------------|-------|-----------------------------------------------------------------------|
| PDFium (`mupdf` / `AndroidPdfViewer`) | PDF | 1 | Sharper than the stock `PdfRenderer`; better large-page handling      |
| Apache Commons Compress | CB7 / CBT | 5 | 7-Zip / TAR archives                                                |
| junrar 7.6.0       | CBR (RAR4) | 5     | **RAR5 is the known gap** — bundle native unrar *and* offer convert-on-import to CBZ |
| Bundled AVIF / JXL decoder | image codecs | 1 | AVIF decodes natively only on API 31+; JXL has no native decoder — bundle a Coil decoder to honor min SDK |

## Vendored Assets (not Gradle dependencies)

Some assets are checked into the repo rather than pulled as a Gradle dependency — the license
lives alongside the asset in `licenses/`, and there's nothing to bump in the version catalog. The
whole `licenses/` directory is wired into the app module's assets (`app/build.gradle.kts`'s
`sourceSets { getByName("main") { assets.srcDirs(...) } }`) and read at runtime by the settings
sheet's Licenses screen (`docs/features/settings-about/`) — a fourth vendored license must also be
added to `ui/settings/AboutLicenses.kt`'s `BUNDLED_LICENSES`, or it packages into the APK without
ever appearing there.

| Asset | Where | License |
|---|---|---|
| Bricolage Grotesque (display typeface) | `app/src/main/res/font/` | `licenses/bricolage-grotesque-OFL.txt` |
| Hanken Grotesk (body typeface) | `app/src/main/res/font/` | `licenses/hanken-grotesque-OFL.txt` |
| Phosphor Icons (20 glyphs, converted to VectorDrawables) | `app/src/main/res/drawable/ph_*.xml`, faced by `ui/designsystem/YattaIcons.kt` | `licenses/phosphor-icons-MIT.txt`, pinned at [phosphor-icons/core](https://github.com/phosphor-icons/core) commit `2b75f3ad12b420c9504ef05df8d2564a28f8500e` — see `docs/features/polish-16-phosphor-icons/` |

## AGP 9 Compatibility Notes

### Critical Requirements

**androidx.hilt 1.4.0+ forces the whole toolchain up.** `hilt-navigation-compose:1.4.0`,
`hilt-lifecycle-viewmodel-compose:1.4.0` (a new artifact in that line) and the
`lifecycle-runtime-compose:2.11.0` it pulls in transitively all publish AAR metadata demanding
**compileSdk ≥ 37 and AGP ≥ 9.1.0**, and AGP 9.1.0 in turn demands **Gradle ≥ 9.3.1**. A dependabot
bump of `androidxHilt`/`hiltNavigationCompose` alone therefore breaks `checkDebugAarMetadata` with 8
issues and takes the build down until all three move together. Landed 2026-08-08; see the compileSdk
spelling note above, which is the second half of the same trap.

**Hilt 2.59+ Required** — older Hilt fails with `BaseExtension not found in AGP 9`.

**KSP 2.3.4+ Required** — older KSP fails with `kotlin.sourceSets DSL is not supported in AGP 9`.
Use the **independent** version format (e.g. `2.3.5`), **not** the old `{kotlin}-{ksp}` format.

### Kotlin Bundling

AGP 9 bundles Kotlin 2.2.10; you cannot downgrade below it. No separate `kotlin-android` plugin
or explicit Kotlin stdlib is needed. The **`kotlin-compose` plugin is still required**.

### Baseline Profile plugin requires 1.5.0+

`androidx.baselineprofile` / `androidx.benchmark` stable releases through 1.4.1 configure the
`com.android.test` module via an `android.build.api.variant.TestExtension` class that AGP 9 removed
(replaced by `TestAndroidComponentsExtension`). Applying the plugin with 1.4.1 against AGP 9.0.1
fails at configuration time: `Extension of type 'TestExtension' does not exist`. AndroidX's own
1.5.0 release notes confirm this — the max supported AGP was bumped starting at `1.5.0-alpha01`.
**1.5.0 stable shipped** (confirmed 2026-09-23 on `dl.google.com/android/maven2`) — the plugin and
`benchmark-macro-junit4` are now pinned to matching `1.5.0` stable versions (#83); keep the two in
lockstep on any future bump, since dependabot has drifted them apart before.

Two DSL details that differ from most blog posts/tutorials (written against 1.2.x–1.4.x):
- `automaticGenerationDuringBuild` lives on the **consumer** (`:app`) module's `baselineProfile {}`
  extension, not the **producer** (`:baselineprofile`) module's — putting it in the producer module
  fails with `Unresolved reference`.
- The producer module's `baselineProfile {}` block (type `BaselineProfileProducerExtension`) only
  takes generation-strategy properties like `useConnectedDevices`.

### Compose Compiler

The Compose Compiler is now a Kotlin compiler plugin, applied via the `kotlin-compose` plugin —
**not** a separate `androidx.compose.compiler` dependency.

```kotlin
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
}
android { buildFeatures { compose = true } }
```

## JUnit 5 Configuration

JUnit 5 needs extra Gradle config. In `app/build.gradle.kts`:

```kotlin
android {
    testOptions {
        unitTests.all { it.useJUnitPlatform() }
    }
}
dependencies {
    testImplementation(libs.junit5.api)
    testRuntimeOnly(libs.junit5.engine)
    testRuntimeOnly(libs.junit5.launcher)   // Required, else "No tests found"
}
```

## Library-Specific Gotchas

### Coil 3.x
- **Group ID changed**: `io.coil-kt` → `io.coil-kt.coil3`.
- `AsyncImage` `fallback`/`error` take `Painter?`, not composable lambdas — use `SubcomposeAsyncImage`
  for composable content in those slots.

### telephoto
- Use the **`zoomable-image-coil3`** artifact (Coil 3), not `zoomable-image-coil` (Coil 2).
- `sub-sampling-image` is the primitive for tile-based subsampling used by the paged reader; it is
  pulled in transitively but declared explicitly so the engine can use it directly.

### Material 3
- Use `PrimaryTabRow`, not the deprecated `TabRow`.

### Room
- `@Database(exportSchema = false)` unless schema versioning is needed.
- **Migrations**: write explicit `Migration(from, to)` objects. **Never** use
  `fallbackToDestructiveMigration()` — it wipes user library data.

### Robolectric / Roborazzi
- **JDK 21 required.** Robolectric 4.16 needs JDK 21 to target SDK 36; this machine's default
  `JAVA_HOME` was JDK 24, which builds/runs fine for everything else but should not be assumed for
  Robolectric work — point `JAVA_HOME` at a JDK 21 (Android Studio ships one at
  `<studio>/jbr`) before running Robolectric/Roborazzi tasks locally. CI is already temurin 21.
- **`generateComposePreviewRobolectricTests` silently produces zero tests if your `@Preview`s are
  `private`** (the norm in this codebase — all 41 of them are). Its `includePrivatePreviews`
  defaults to `false`; there is no warning, no failure, just an empty run. Confirmed empirically
  2026-08-01 (test-layer plan Layer 0b spike): with the plan-specified config
  (`enable = true; packages = [...]`), `recordRoborazzi` recorded 0 generator-produced goldens.
  **Fix**: set `includePrivatePreviews = true` inside `generateComposePreviewRobolectricTests { }`
  — discovers all 40 (of 41; one `@Preview` lives outside `packages`).
- **The generated preview tests hardcode `@Config(sdk = [33])`**, which is below this project's
  `minSdk = 34`. Robolectric refuses to parse the test APK at all —
  `PackageParser$PackageParserException: Requires newer sdk version #34 (current version is #33)`
  — so with `includePrivatePreviews = true` on, every discovered preview test failed the same way,
  100%. **Fix, confirmed 2026-08-01**: `robolectricConfig.put("sdk", "[34]")` — the *bracket-string*
  form, not `"34"`. The naive `"34"` (no brackets) really does template a scalar
  (`@Config(sdk = 34)`) where `@Config.sdk` needs an `IntArray`, which fails to compile — but the
  fix isn't a guess: decompiling `GenerateComposePreviewRobolectricTestsExtension.class` out of the
  resolved `roborazzi-gradle-plugin-1.70.0.jar` (no `-sources.jar` is published; read via `javap -v`
  on the extracted `.class`, since Kotlin `invokedynamic` string-concat recipes don't show up as
  plain ASCII strings) shows the plugin's *own* default is
  `robolectricConfig.convention(mapOf("sdk" to "[33]"))` — i.e. Roborazzi already ships the
  bracket-string workaround for its own default; a caller override just needs to mirror that
  format. The codegen does a literal `"$key = $value"` substitution (confirmed from the same
  bytecode: the `StringConcatFactory` recipe for the per-entry line is ` = `, and the
  wrapping recipe is `@Config()`), so whatever string you pass becomes the annotation body
  verbatim — `"[34]"` is valid Kotlin annotation-array syntax, `"34"` is not.
- **`recordRoborazzi` (real capture) and plain `test` (regular `testDebugUnitTest`) disagree on
  pass/fail for the same generated test class**, confirmed 2026-08-01. Once the two fixes above are
  in place, `recordRoborazzi` — which forces an actual composition + capture — surfaces 8 of the 40
  previews (`LibraryScreenContentEmptyPreview`/`LoadedPreview`, all four
  `SeriesDetailScreenContent*Preview`s, `ReaderScreenContentLoadedPreview`,
  `ReaderTopBarPreview`) failing with `IllegalStateException: No GlassModalController in scope —
  GlassModalHost must wrap the app content` — a real, pre-existing gap: those composables call
  `requireGlassModalController()` during composition (not lazily inside a click handler), and their
  bare `@Preview`s don't wrap themselves in `GlassModalHost` the way the real app's composition root
  does. This is a Layer 3 concern (`setYattaContent`'s `GlassModalHost { content() }` wrapper), not
  an SDK-config problem. Plain `./gradlew test` does **not** fail on these: outside explicit
  record/verify mode Roborazzi's capture path is best-effort/non-fatal, so `testDebugUnitTest`
  reports all 40 generated tests passing (579 total, 0 failed) even though the same class's
  `recordRoborazzi` run reports 8 failures. Don't take a green `./gradlew test` as proof the preview
  sweep is healthy — only `recordRoborazzi`/`verifyRoborazzi` actually exercise it.
- **Coil has no `LocalAsyncImagePreviewHandler` configured** (test-layer plan Layer 5d, still open).
  Recorded goldens of cover-bearing previews (`CoverCard`, `YattaHero*`) show Coil's default error
  drawable — a light open-book glyph on the covers' dark placeholder background — not blank space
  and not real cover art. Looks visually consistent across previews (same glyph every time), but is
  still unverified for determinism across machines/CI without a preview handler.
- **Golden footprint at one qualifier is small.** The 2026-08-01 spike recorded 33 PNGs (32
  previews + the pre-existing `GlassSurfaceSmokeTest`) at **330 KB total** — well inside the ~40 MB
  budget Layer 5 sets, though this is the un-curated single-qualifier sweep, not the curated
  multi-qualifier subset (Layer 5c) which will cost more.
- `unitTests.isIncludeAndroidResources = true` is required for Robolectric — without it,
  resource-touching code fails to resolve under `testDebugUnitTest`.
- Roborazzi's own startup check recommends
  `it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"` in `unitTests.all { }` for
  image fidelity (Robolectric 4.12.2+).
- Haze's `RenderEffect`-based blur does **not** render under Robolectric Native Graphics: a
  `FloatingGlassPanel` over a striped backdrop recorded as a flat, opaque, unblurred fill with no
  exception — confirmed by eye on the recorded PNG, not inferred from a lack of errors. Goldens
  involving glass chrome will catch layout/type/spacing/colour regressions but not blur regressions.

## Adding / Updating Dependencies

1. Search the web for the latest stable version.
2. Verify compatibility with AGP 9.3.1, Kotlin 2.2.10, min SDK 34, correct group/artifact.
3. Add to `gradle/libs.versions.toml` (never hardcode).
4. `.\gradlew.bat assembleDebug`, then `.\gradlew.bat test`. Fix issues before committing.
5. Update this doc if compatibility notes change.

## Common Build Issues

| Symptom | Cause | Fix |
|---------|-------|-----|
| `BaseExtension not found` | Hilt < 2.59 with AGP 9 | Update Hilt to 2.59+ |
| `kotlin.sourceSets DSL not supported` | KSP < 2.3.4 with AGP 9 | Update KSP to 2.3.6 |
| `No tests found` | Missing `junit-platform-launcher` | Add `testRuntimeOnly(libs.junit5.launcher)` |
| Coil images not loading | Old `io.coil-kt` group | Use `io.coil-kt.coil3` |
| Compose compiler errors | Using the old compiler dependency | Apply the `kotlin-compose` plugin instead |
| `Extension of type 'TestExtension' does not exist` applying `androidx.baselineprofile` | Plugin version < 1.5.0-alpha01 with AGP 9 | Use `1.5.0`+ (see Baseline Profile note above) |
| R8 `Missing class com.github.luben.zstd.ZstdInputStream` / `org.slf4j.impl.StaticLoggerBinder` on `assembleRelease` | commons-compress references its optional Zstandard codec and an SLF4J binding, neither of which is on the classpath | `-dontwarn` both in `app/proguard-rules.pro` (already added — see [[ship-to-device-design]]) |
| `Unresolved reference: apiLevel` configuring `testOptions.managedDevices` | `ManagedVirtualDevice.apiLevel` was removed in AGP 9's managed-device DSL | Use `sdkVersion` instead — confirmed by reading `gradle-api-9.0.1-sources.jar`; most managed-device tutorials predate this and still show `apiLevel` |
| `recordRoborazzi` records 0 goldens from `generateComposePreviewRobolectricTests` with no error | Every `@Preview` in this codebase is `private fun`; `includePrivatePreviews` defaults to `false` | Set `includePrivatePreviews = true` in the `generateComposePreviewRobolectricTests { }` block |
| `PackageParser$PackageParserException: Requires newer sdk version #34 (current version is #33)` running a generator-produced preview test | The generated test hardcodes `@Config(sdk = [33])`, below this project's `minSdk = 34` | `robolectricConfig.put("sdk", "[34]")` — bracket-string form; a bare `"34"` templates an `Int` scalar where `@Config.sdk` needs an `IntArray` and fails to compile. See the gotchas above for how this was confirmed by decompiling the plugin jar |
| `Cannot access 'val RowColumnParentData?.weight: Float': it is internal in file` calling `.weight()` inside a `ColumnScope`/`RowScope` | An explicit `import androidx.compose.foundation.layout.weight` shadows the member extension with an internal top-level symbol of the same name | Delete the import — `weight()` resolves via the `ColumnScope`/`RowScope` receiver, no import needed |
| `Could not resolve androidx.exifinterface:exifinterface:<newer>` — `Cannot find a version ... that satisfies ... {strictly <older>}` on `debugAndroidTestRuntimeClasspath` | Gradle's dependency-consistency check: some other androidx artifact already constrains this module to an older version transitively, and the androidTest classpath must resolve consistently with `debugRuntimeClasspath`. Hit this at `1.4.1`/`1.4.2` until the surrounding androidx bump (#75, 2026-09-23) moved the transitive constraint forward | Pin `exifinterface` in the catalog to whatever version the transitive constraint demands — check with `./gradlew.bat app:dependencies --configuration debugAndroidTestRuntimeClasspath` |
