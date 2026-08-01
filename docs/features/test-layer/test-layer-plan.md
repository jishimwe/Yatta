---
type: plan
feature: test-layer
status: planned
tags:
  - type/plan
  - status/planned
  - feature/test-layer
---

# Test layer — instrumented + visual regression — Plan

> The structural gap both project-state audits keep flagging and neither closed: [[project-state-2026-07-05]]
> and [[project-state-2026-07-18]] each list "no screenshot tests" and "GMD not configured" under the
> *same* heading, a fortnight apart. §10 of [[comic-reader-android-plan]] has called for Compose UI
> tests and Roborazzi since Phase 0; §13.3 still lists their absence as bar-lowering for a public 1.0.

## Context

Yatta's JVM unit tests are strong where they reach — 341+ tests over pure selectors and ViewModels,
with the `selectX(...)` / `FooScreenContent()` seams deliberately built to keep logic testable. But
three things the product's thesis depends on have **no automated coverage at all**, and the cause is
structural rather than neglect: nothing below the JVM runs unless someone hand-attaches a tablet, so
whatever exists there rots quietly between device days.

**1. `MIGRATION_4_5` has zero tests.** `YattaDatabase` is at `version = 5` and `app/schemas/` holds
`5.json`, but `MigrationTest`'s KDoc and its six test methods stop at `3→4`. The v4→v5 migration adds
`number_kind` / `year` / `edition` — the exact columns behind the hero-marquee DAO bug where those
fields were only ever written on insert, found by hand-pulling the on-device Room DB rather than by a
test. There is also no full `1→5` chain test. [[project-state-2026-07-18]] called instrumented tests
"three schema-hops stale"; it is now four.

**2. Decode has never been executed.** `app/src/test/java/com/jpishimwe/yatta/reader/Fixtures.kt`
says so in its own KDoc: it writes image *headers* with "no decodable pixel data … because decode is
telephoto's job and is mocked." `PdfComicSourceTest` mocks `PdfDocumentRenderer`, so `PdfRenderer`
never runs. For a product whose stated identity is *"fidelity is the product … never nearest-neighbor
scale, never load a whole archive into memory"*, real `BitmapFactory`, EXIF rotation, subsample
selection and PDF render are entirely unverified.

**3. No Compose UI test exists.** Every screen already has the `FooScreenContent()` seam
[[style-guide]] mandates *for testing* ("Test `FooScreenContent()`, not `FooScreen()`"), and nothing
tests any of them. Only two `testTag`s exist app-wide — `cover_card` and `reader_page` — and both were
added for the baseline-profile UiAutomator journey, not for tests.

**4. No visual regression** for a ~4k-line design system whose entire value proposition *is* visual:
the motion grammar, cover-derived palette theming, Haze glass, and the modal families are all
regression-prone in ways unit tests structurally cannot see.

### Outcome

Three layers, each one command, two of which need no device at all.

| Layer | Command | Device? | CI |
|---|---|---|---|
| Visual regression (JVM / Robolectric) | `verifyRoborazzi` | no | blocking, in `verify.yml` |
| Instrumented (GMD emulator) | `tabletsGroupDebugAndroidTest` | no | nightly + dispatch |
| Instrumented (physical Tab S11) | `connectedDebugAndroidTest` | yes | manual |

## Scope

**In:** GMD configuration; Room migration + DAO coverage; on-device decode/engine fidelity suite;
Compose UI tests over the existing `*Content` composables; Hilt-injected end-to-end tests over Room,
DataStore and the three Workers; Roborazzi visual regression driven off the existing `@Preview`s;
CI wiring for all three.

**Out:** Macrobenchmark performance assertions (the `:baselineprofile` module owns that seam and stays
manual on the physical tablet — see [[ship-to-device-design]]); multi-module extraction; any change to
app runtime behaviour. The one exception to that last point is the `StubDocumentsProvider` in Task 4c,
which adds a test-only provider, not a production code path.

**Size, honestly:** six substantial commits, more than one session. Layers 1–5 are mutually
independent once Layer 0 lands, so the work can stop cleanly after any of them. Recommended landing
order is by value-per-hour: **0 → 1 → 5 → 2 → 3 → 4**.

## Approach

Versions verified against Maven Central and GitHub releases on 2026-08-01, per [[process]]'s
dependency rule. The AGP 9 managed-device DSL was read out of the resolved
`gradle-api-9.0.1-sources.jar` rather than assumed — this matters, see the `sdkVersion` note below.

### 0. Build infra

Add to `gradle/libs.versions.toml`:

| Entry | Version | Note |
|---|---|---|
| `robolectric` | `4.16.1` | latest stable; 4.16 added SDK 36 and **requires JDK 21** for it |
| `roborazzi` | `1.70.0` | released 2026-07-20; plugin + `roborazzi`, `roborazzi-compose`, `roborazzi-junit-rule`, `roborazzi-compose-preview-scanner-support` |
| `composablePreviewScanner` | `0.9.1` | `io.github.sergio-sastre.ComposablePreviewScanner:android`; contemporaneous with Roborazzi 1.70.0 |
| `hilt-android-testing` | reuse `hilt = "2.59"` | |
| `androidx-work-testing` | reuse `work = "2.11.2"` | |
| `androidx-test-orchestrator` | new | per-test state isolation |
| `junit5-vintage-engine` | reuse `junit5 = "5.11.4"` | runs JUnit 4 Robolectric tests under the existing `useJUnitPlatform()` |

`junit = "4.13.2"` is already in the catalog and currently **unused** — this is what starts using it.

In `app/build.gradle.kts`. Note `apiLevel` is **deprecated in AGP 9** in favour of `sdkVersion`:

```kotlin
defaultConfig {
    testInstrumentationRunner = "com.jpishimwe.yatta.HiltTestRunner"   // was AndroidJUnitRunner
    testInstrumentationRunnerArguments["clearPackageData"] = "true"
}

testOptions {
    unitTests.isReturnDefaultValues = true
    unitTests.isIncludeAndroidResources = true          // required by Robolectric
    unitTests.all { it.useJUnitPlatform() }

    execution = "ANDROIDX_TEST_ORCHESTRATOR"            // fresh process + cleared data per test

    managedDevices {
        localDevices {
            create("pixelTabletApi34") {                // primary — tablet-shaped, matches minSdk
                device = "Pixel Tablet"
                sdkVersion = 34
                systemImageSource = "aosp-atd"          // headless-optimised
                require64Bit = true
            }
            create("pixelTabletApi36") {                // top of the supported range (targetSdk 36)
                device = "Pixel Tablet"
                sdkVersion = 36
                systemImageSource = "aosp"              // aosp-atd may not exist at 36
                require64Bit = true
            }
        }
        groups {
            create("tablets") {
                targetDevices.add(allDevices["pixelTabletApi34"])
                targetDevices.add(allDevices["pixelTabletApi36"])
            }
        }
    }
}

roborazzi {
    @OptIn(ExperimentalRoborazziApi::class)
    generateComposePreviewRobolectricTests {
        enable = true
        packages = listOf("com.jpishimwe.yatta.ui")
    }
}
```

Plus `kspAndroidTest(libs.hilt.android.compiler)`, `androidTestUtil(orchestrator)`,
`androidTestImplementation` for hilt-testing / work-testing, and `testImplementation` for
robolectric + roborazzi + preview-scanner.

**Four unknowns to settle inside this layer, before any suite is written on top of them:**

1. **Haze under Robolectric.** The design system's glass is `RenderEffect` blur; Robolectric Native
   Graphics may not implement it. Record one `GlassSheet` golden and look. If blur is unsupported,
   accept unblurred goldens — they still catch layout, type, spacing and colour regressions — and
   document it. Do **not** add a test-only fake that changes what ships.
2. **JDK 21 + `compileSdk 36.1`.** CI is already temurin 21; confirm the local Gradle JVM matches.
   Robolectric supports SDK 36 but has no concept of the *minor* API level this project compiles
   against (`minorApiLevel = 1`) — if that trips, pin tests with `@Config(sdk = [34])`.
3. **Orchestrator × GMD.** Orchestrator is what keeps real DataStore files and Room databases from
   leaking between Layer 4 tests. There is a historical AGP issue about the two not composing; verify
   on the API 34 device first, and fall back to explicit per-test cleanup if it bites.
4. **`pageAlignment` on the API 36 device.** AGP 9 warns when the default is used above API 35 because
   it cannot pick the validated image offline. Set it explicitly once the warning appears.

### 1. Data & migrations (instrumented)

Lands first because it is cheap, closes a live correctness gap, and is what proves GMD actually works.

### 2. Engine & decode fidelity (instrumented)

A real corpus under `app/src/androidTest/assets/corpus/`, with a committed generator so provenance is
reproducible rather than folklore. This is the layer that earns the whole plan: it is the first time
any pixel in this project gets decoded by a test.

### 3. Compose UI flows (instrumented)

`SeriesDetailScreenContent` calls `requireGlassModalController()` and NPEs without a host, so the test
harness must mirror the real composition root — but only that far. `Modifier.coverSharedElement`
already null-guards on both `LocalSharedTransitionScope` and `LocalAnimatedVisibilityScope`, so **no
`SharedTransitionLayout` is needed**:

```kotlin
fun ComposeContentTestRule.setYattaContent(
    reduceMotion: Boolean = true,          // deterministic by default
    content: @Composable () -> Unit,
) = setContent {
    YattaTheme(reduceMotionOverride = reduceMotion) {
        GlassModalHost { content() }
    }
}
```

### 4. Hilt end-to-end (instrumented)

**The trap, written down because it will otherwise cost an afternoon:** `YattaApplication` implements
`Configuration.Provider` *and* `AndroidManifest.xml` removes `WorkManagerInitializer`.
`HiltTestApplication` does neither, so `WorkManager.getInstance()` throws. Worker tests must use
`TestListenableWorkerBuilder` with the injected `HiltWorkerFactory` — never the singleton.

### 5. Roborazzi visual regression (JVM)

**46 `@Preview`s across 24 files already exist.** `generateComposePreviewRobolectricTests` turns them
into goldens with zero per-screen authoring — the highest-leverage item in this plan. Two risks here
are bigger than the feature itself and must be decided up front:

**Cross-OS determinism → CI is canonical.** Robolectric renders through per-OS native binaries.
Goldens recorded on this Windows machine and verified on `ubuntu-latest` are very likely to differ en
masse, which would make the gate useless on day one. **Decision: goldens are recorded in CI and only
in CI.** A `record-goldens.yml` on `workflow_dispatch` runs `recordRoborazzi` on `ubuntu-latest` and
commits the PNGs; `verify.yml` then verifies on the same runner OS, so the cross-OS failure class
never arises. Locally, `compareRoborazzi` is for eyeballing only — never commit a locally recorded
golden. Set a small `changeThreshold` for anti-aliasing noise.

**Repo bloat → an explicit budget.** `.git` is **16 MB today**. 46 previews at device resolution across
three size classes is plausibly 100 MB+ of PNG — a 7× repo blowup, permanently, in history. So: the
auto-generated sweep records at **one** qualifier; multi-qualifier goldens (phone / tablet-landscape /
DeX-width via `RobolectricDeviceQualifiers`) are restricted to a **curated ~6-screen adaptive subset**,
which still closes §10's "across size classes" clause and gives [[window-adaptivity-plan]] the
regression net it entirely lacks; apply `RoborazziOptions.RecordOptions(resizeScale = 0.5)`; and
**measure total golden bytes after the first record, curating down if it exceeds ~40 MB.**

### 6. CI wiring

`verify.yml` gains `verifyRoborazzi` as a **blocking** step — defensible only *because* goldens are
CI-recorded on the same OS. Instrumented tests stay **off** the per-push path: [[ci-release-plan]] §7
already made that call ("emulator jobs are slow and flaky"), and this plan honours it rather than
quietly reversing it.

## Tasks

**Layer 0 — infra**

0a. Version-catalog entries + `app/build.gradle.kts` block above; resolve the four unknowns.
0b. Confirm `ktlintCheck`, `assembleDebug`, and the existing 341 `testDebugUnitTest` stay green.

**Layer 1 — data & migrations**

1a. `MigrationTest`: `migrate4To5_addsNumberKindYearEdition_defaultsExistingRows`,
    `migrate4To5_newColumnsAreWritable`, and a full-chain `migrate1To5_preservesData` that seeds v1 and
    runs every migration in sequence. The chain test is what stops the *next* hop rotting.
1b. `DaoTest`: the `number_kind`/`year`/`edition` **update** path (the hero-marquee bug was "written
    only on insert" — this is the regression test that never existed), `SeriesDao`'s `COALESCE`
    in-progress-cover subquery (polish-02), `getLibraryStats` (polish-18), and `locked_fields` /
    `fetched_json` round-trips (unified-modals).

**Layer 2 — engine & decode fidelity**

2a. Corpus + generator under `tools/`: JPEG at EXIF orientations 1/3/6/8, PNG with alpha, WebP,
    progressive JPEG, 16-bit grayscale PNG, a 1-page PDF, one huge-but-compressible PNG (~8000×8000),
    a CBZ wrapping several of the above, and a deliberately truncated archive.
2b. Suites under `app/src/androidTest/java/com/jpishimwe/yatta/reader/`:

| Test | What it proves that nothing proves today |
|---|---|
| `ExifOrientationReaderAndroidTest` | Real EXIF bytes rotate to the right final orientation |
| `BitmapDownscalerAndroidTest` | Two-pass downscale preserves aspect, picks the right sample size, is not nearest-neighbour |
| `ZipComicSourceAndroidTest` / `FolderComicSourceAndroidTest` | Real archive → real `SubSamplingImageSource`, correct page order and dimensions |
| `PdfComicSourceAndroidTest` | Real `PdfRenderer`: page count, render at target size, renderer closed (no leak) |
| `PageThumbnailStoreAndroidTest` | Real JPEG output, eviction, byte cap — the OOM regression behind Page Thumbnails v2 |
| `SpreadCompositorAndroidTest` | Two real bitmaps composite in correct LTR/RTL order |
| `MemoryBudgetAndroidTest` | Budget derived from a real `ActivityManager` heap class |

Mark the huge-image case `@LargeTest` so a fast pass can exclude it.

**Layer 3 — Compose UI flows**

3a. `YattaTestHarness.kt` (the `setYattaContent` extension above).
3b. `YattaTestTags` in `ui/designsystem/`. Keep `cover_card` and `reader_page` **byte-identical**:
    `BaselineProfileGenerator` finds them via `By.res(packageName, "cover_card")`, so renaming them
    silently breaks profile generation. Policy: prefer semantics (text / `contentDescription` / role)
    matchers; add a tag only for structural nodes semantics cannot address.
3c. `LibraryScreenContentTest` — Loading → `LibrarySkeleton`, Loaded → covers, search filtering + live
    match count, empty state, cover tap and long-press callbacks.
3d. `SeriesDetailScreenContentTest` — grid, hero, match-mode bar and selection.
3e. `ReaderScreenContentTest` — page render, chrome toggle, page-grid drag-up, RTL ordering, tracker.
3f. `ComicSheetContentTest` (view / act / edit, per-field lock toggle, reset-to-fetched),
    `SettingsSheetContentTest`, `MetadataMatchSheetContentTest`.
3g. `GlassModalHostTest` — open/close, back dismissal, and the `hideFromAccessibility` contract while
    a modal is open, which `GlassModalHost.kt` explicitly defers to "on-device behaviour".
3h. One shared **accessibility sweep**: every actionable node carries a description and meets the
    48 dp target `YattaShapes.action` promises.

Use `mainClock.autoAdvance = false` for any assertion about motion.

**Layer 4 — Hilt end-to-end**

4a. `HiltTestRunner : AndroidJUnitRunner` returning `HiltTestApplication`. This runner swap applies to
    **all** existing instrumented tests; `DaoTest` / `MigrationTest` / `CbzMetadataWriterTest` only use
    `ApplicationProvider` so they are unaffected, but re-run them to confirm.
4b. `@UninstallModules(DatabaseModule::class)` + in-memory Room. Suites:
    `LibraryRepositoryAndroidTest` (multi-root union queries, mark-read at comic and series scope),
    `AppSettingsStoreAndroidTest` / `ComicSettingsStoreAndroidTest` (real DataStore files — where
    orchestrator earns its place), `MetadataWriteWorkerTest` (real CBZ round-trip, locked fields
    actually honoured), `ConvertComicWorkerTest` (real CBR/CB7/CBT → CBZ).
4c. **`StubDocumentsProvider`.** `LibraryScanWorker.walkTree` uses `DocumentsContract` +
    `contentResolver` against a tree URI, which a test cannot obtain without user interaction. A
    test-only provider in the androidTest manifest, serving a real temp directory as a SAF tree, is
    the only way the scanner is ever tested end-to-end. **Riskiest item in the plan** — if it proves
    disproportionate, cover everything below the walk and *say so in the design doc* rather than
    implying the scanner is covered.

**Layer 5 — visual regression**

5a. Enable preview-test generation; record the first goldens via CI; measure total bytes against the
    ~40 MB budget and curate.
5b. Hand-written goldens for states previews don't reach: `LibrarySkeleton`, error states, match mode,
    a stacked modal.
5c. Curated multi-qualifier subset (~6 adaptive screens).
5d. Coil determinism: 19 `AsyncImage` call sites and no preview handler today — provide
    `LocalAsyncImagePreviewHandler` returning a deterministic painter, or goldens will flap.
5e. Goldens in `app/src/test/screenshots/`, marked binary in `.gitattributes`.

**Layer 6 — CI**

6a. `verify.yml`: `./gradlew verifyRoborazzi` after the unit-test step, uploading the compare report on
    failure.
6b. `record-goldens.yml`: `workflow_dispatch`, `ubuntu-latest`, `recordRoborazzi`, commits the PNGs.
    Needs `permissions: contents: write` — every existing workflow is `contents: read`, so this is a
    deliberate, isolated exception; uploading an artifact to commit by hand is the fallback.
6c. `instrumented.yml`: `workflow_dispatch` + nightly `schedule` on `ubuntu-latest` (KVM), running
    `tabletsGroupDebugAndroidTest`, uploading reports. Non-blocking.
6d. Leave `.githooks/pre-push` alone (ktlint only) — screenshots are too slow for a push gate.

**Docs**

7a. [[style-guide]] §Testing: the three-layer split, the testTag policy including the
    `cover_card` / `reader_page` warning, the CI-canonical golden rule, and an explicit note that the
    300-line file cap does not apply to test classes (`DaoTest` is already 472).
7b. `CLAUDE.md`: Build Commands gains the three new commands; Quality Checklist gains `verifyRoborazzi`.
7c. `docs/features/test-layer/test-layer-design.md` after implementation, per [[process]].

## Open questions

- **Does `aosp-atd` publish an API 36 image?** If not, `pixelTabletApi36` falls back to `aosp` (already
  written that way) and the group runs slower. Resolve empirically in Task 0a.
- **Is blocking `verifyRoborazzi` sustainable?** The CI-canonical golden decision is what makes it
  defensible. If it still flaps across a few runs, demote to `continue-on-error` rather than deleting
  it, and record why in the design doc.

## Verification

```bash
.\gradlew.bat ktlintCheck                            # clean, incl. new test sources
.\gradlew.bat assembleDebug                          # green
.\gradlew.bat testDebugUnitTest                      # 341+ existing tests still pass
.\gradlew.bat compareRoborazzi                       # local eyeball only — do NOT commit these
.\gradlew.bat pixelTabletApi34DebugAndroidTest       # GMD, no device attached
.\gradlew.bat connectedDebugAndroidTest              # physical Tab S11
```

Goldens are seeded by dispatching `record-goldens.yml`, then pulling the commit it makes.

Then prove the gates actually gate — the discipline [[ci-release-plan]] used when it dry-ran the
version/tag-drift check on purpose:

- Revert one line of `MIGRATION_4_5` → the new migration test goes **red**.
- Nudge a `Spacing` token by 4 dp → `verifyRoborazzi` goes **red** with a readable diff image.
- Feed `ExifOrientationReaderAndroidTest` an orientation-6 JPEG with rotation disabled → **red**.
- Rename `cover_card` → `LibraryScreenContentTest` **and** the baseline-profile journey both break,
  confirming the tag contract is real.
- Push a branch → `verify.yml` runs `verifyRoborazzi`; dispatch `instrumented.yml` → GMD job green.
