---
type: plan
feature: test-layer
status: implemented
tags:
  - type/plan
  - status/implemented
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

> **Versions have since moved (2026-08-02).** A dependabot batch bumped Hilt to 2.60.1, Room to
> 2.8.4, JUnit 5 to **JUnit 6.1.2**, uiautomator to 2.4.0 and junrar to 7.6.0. The table above is
> kept as the record of what this layer was built against; `dependencies.md` carries the current
> stack. All of it was re-verified after the bump: 598 unit tests (including every Robolectric class
> via the vintage engine, which survives the JUnit 6 major), 66 instrumented on GMD,
> `:baselineprofile` compiles, and Room 2.8.4 did **not** rewrite `app/schemas/` — the migration
> chain is unchanged.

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

**Status: implemented, corrected against reality below.** **46 `@Preview`s across 24 files already
exist.** `generateComposePreviewRobolectricTests` turns them into goldens with zero per-screen
authoring — the highest-leverage item in this plan, and it works: `includePrivatePreviews = true`
(the sweep only reaches previews via `@Preview` visibility, and most of this codebase's are
`private`) paired with `robolectricConfig.put("sdk", "[34]")` — the **bracket-string** form. The
plugin's own convention default is `robolectricConfig.convention(mapOf("sdk" to "[33]"))`, below
this project's `minSdk 34`, and the value is substituted **verbatim** into `@Config(sdk = $value)`,
so a bare `"34"` compiles to an `Int` scalar where Kotlin needs an `IntArray` and fails outright —
the bracket form is required, not cosmetic.

**The corrected finding — the sweep covers atoms and state variants well, but screens uselessly.**
Every screen-level golden the sweep records comes out **320×470** — Compose preview's wrap-content
default, not any real device. For a tablet-first app this regression-tests almost nothing:
`LibraryScreenContentLoadedPreview` at 320×470 is visibly cut off mid-cover-card. The design-system
atoms (`SheetCover` 40×60, `SectionHeader` 320×80) need no such correction — they're meant to be
intrinsically sized — and previews that already declare explicit `widthDp`/`heightDp`
(`SeriesDetailScreenContentCompactInProgressPreview` → 411×891) size correctly, proving the
mechanism itself was never the problem. **This is the plan's biggest correction**: Task 1 of the
test-layer work added hand-written goldens under
`app/src/test/java/com/jpishimwe/yatta/roborazzi/*GoldenTest.kt`, independent of the generated sweep,
pinning `LibraryScreenContent`/`SeriesDetailScreenContent`/
`ReaderScreenContent`/`RecentlyAddedScreenContent`/`ComicSheetContent`/`SettingsSheetContent` at real
device qualifiers via `@Config(qualifiers = ...)` built on Roborazzi's own
`com.github.takahirom.roborazzi.RobolectricDeviceQualifiers` (`PixelTablet`/`Pixel6`, plus a
hand-derived tablet-portrait rotation of `PixelTablet` — `@Config` is an annotation, so a portrait
qualifier can't be *computed* from the landscape one at runtime, only hand-typed from it). Hand-written
tests aren't subject to the sweep's `robolectricConfig` codegen quirk above, so they carry a plain
`@Config(sdk = [34])` directly.

**Haze's `RenderEffect` blur does not render under Robolectric.** Confirmed by eye on the recorded
`GlassSurfaceSmokeTest` golden (Layer 0's unknown #1): a flat tint, no backdrop sampling — Robolectric
Native Graphics accepts the `RenderEffect` call without throwing but doesn't composite it. Goldens
still catch layout, type, spacing and colour regressions, which is the majority of what this test
layer is for. **Accepted, not worked around** — no test-only fake was added, per the plan's own
instruction not to let a test concern leak into production code.

**Coil's `LocalAsyncImagePreviewHandler` silently no-ops without `LocalInspectionMode`.** Coil3's
`AsyncImage` only consults the preview handler when `LocalInspectionMode.current == true`
(`coil3.compose.internal.previewHandler()`) — confirmed by reading Coil's source, then confirmed
empirically by giving a preview fixture a real `coverThumbPath` and observing the golden was
byte-identical with and without the handler installed until `LocalInspectionMode` was also forced.
This is genuinely load-bearing, not a formality: without it, the 19+ `AsyncImage` call sites hit the
real singleton `ImageLoader`, which is nondeterministic across machines and, when it inevitably fails
to resolve a local `content://` cover URI under Robolectric, falls back to a drawable that reads as
"real" rather than "synthetic." The wrapping composable (`YattaDeterministicPreviewContent`) is
shared between the generated sweep's custom `ComposePreviewTester` and the hand-written goldens'
`setYattaGoldenContent` harness, so the two paths can't drift apart.

**`./gradlew test` stays green even when previews fail to render.** Roborazzi's capture is non-fatal
outside record/verify mode — a broken preview shows up as a normal test pass in `testDebugUnitTest`,
silently. This is *why* the CI gate has to be `verifyRoborazzi` specifically, not just "tests pass";
`test`/`testDebugUnitTest` cannot stand in for it.

**Cross-OS determinism → CI is canonical, and this now has a proven track record.** Robolectric
renders through per-OS native binaries. Goldens recorded on this Windows machine and verified on
`ubuntu-latest` are very likely to differ en masse, which would make the gate useless on day one.
**Decision: goldens are recorded in CI and only in CI.** `record-goldens.yml` on `workflow_dispatch`
runs `recordRoborazzi` on `ubuntu-latest` and commits the PNGs, including the `contents: write`
elevation this needs over every other workflow's `contents: read` default; `verify.yml` then verifies
on the same runner OS, so the cross-OS failure class never arises. This has now actually run
end-to-end, not just been designed: the initial 41 goldens were recorded this way and committed by
the workflow itself. Locally, `compareRoborazzi`/scoped `recordRoborazzi --tests ...` runs are for
eyeballing only — never commit a locally recorded golden.

**Repo bloat → the budget concern was overblown; the constraint it drove is relaxed.** The plan
originally worried `.git` (16 MB at the time) could blow up 7× and restricted the auto-generated sweep
to **one** qualifier, pushing multi-qualifier coverage into a small curated subset with a mandatory
`resizeScale`. The actual measurement: **41 goldens, 438 KB, after the full sweep + one hand-written
smoke test.** PNG compresses this design system's flat colour fields and sharp typography extremely
well — a full device-resolution capture (2560×1600 at the tablet-landscape qualifier) still lands
well under 100 KB per image. Task 1's 19 additional hand-written screen goldens at real device
qualifiers measured ~1.2 MB locally (not committed — see the CI-canonical rule above), for a
projected total near **1.7 MB for 60 goldens** — nowhere near the original ~40 MB ceiling. No
`resizeScale` was needed anywhere. Stated plainly: the single-qualifier restriction on the sweep was
unnecessary caution, and multi-qualifier coverage should be judged on regression value, not on a repo
size budget.

### 6. CI wiring

`verify.yml` gains `verifyRoborazzi` as a **blocking** step — defensible only *because* goldens are
CI-recorded on the same OS. Instrumented tests stay **off** the per-push path: [[ci-release-plan]] §7
already made that call ("emulator jobs are slow and flaky"), and this plan honours it rather than
quietly reversing it.

## Tasks

**Layer 0 — infra — done**

0a. Version-catalog entries + `app/build.gradle.kts` block above; resolve the four unknowns. ✅ All
    four resolved — see the "5. Roborazzi visual regression" section above for the SDK-config and
    Haze-blur findings; JDK 21 confirmed as the required local Gradle JVM (Android Studio's bundled
    JBR, not the machine default); orchestrator × GMD and `pageAlignment` remain untested until Layer
    4's instrumented suites actually run.
0b. Confirm `ktlintCheck`, `assembleDebug`, and the existing 341 `testDebugUnitTest` stay green. ✅
    (598 as of the Task-1 hand-written goldens.)

Also found and fixed along the way, not called out in the original plan: **9 previews that were
already broken**, invisible until something actually tried to capture them (`./gradlew test` alone
never would have caught this — see the "sweep" finding above). 8 were missing `GlassModalHost` around
a composable that reaches `requireGlassModalController()`; 1 was a `ReaderScreenContentLoadingPreview`
-adjacent stub that called `error("preview stub")`, which only throws once something drives the
composable to completion (Roborazzi's capture rule does; an IDE preview's single-shot render didn't
happen to).

**Layer 1 — data & migrations — done**

1a. `MigrationTest`: `migrate4To5_addsNumberKindYearEdition_defaultsExistingRows`,
    `migrate4To5_newColumnsAreWritable`, and a full-chain `migrate1To5_preservesData` that seeds v1 and
    runs every migration in sequence. The chain test is what stops the *next* hop rotting.
1b. `DaoTest`: the `number_kind`/`year`/`edition` **update** path (the hero-marquee bug was "written
    only on insert" — this is the regression test that never existed), `SeriesDao`'s `COALESCE`
    in-progress-cover subquery (polish-02), `getLibraryStats` (polish-18), and `locked_fields` /
    `fetched_json` round-trips (unified-modals).

**The real finding underneath Layer 1**, worth recording on its own: the schema assets
(`app/schemas/*.json`) were never wired into the `androidTest` source set's assets before this work.
`MigrationTest` existed and had six methods, but every one of them had been silently unable to load a
prior-version schema to migrate *from* — meaning `MigrationTest` **had never actually passed since it
was written**, through every migration this app has shipped. Nothing caught it because nothing ran it;
this is the exact "rots quietly between device days" failure mode the plan opens with, just found one
layer earlier than expected.

**Layer 2 — engine & decode fidelity — done (2026-08-02), except the deliberately-dropped
`MemoryBudgetAndroidTest`**

2a. Corpus + generator under `tools/`: JPEG at EXIF orientations 1/3/6/8, PNG with alpha, WebP,
    progressive JPEG, 16-bit grayscale PNG, a 1-page PDF, one huge-but-compressible PNG (~8000×8000),
    a CBZ wrapping several of the above, and a deliberately truncated archive. ✅ Done — the four
    fixtures still missing as of the design doc's first pass (real-alpha PNG, progressive JPEG,
    16-bit grayscale PNG, the huge PNG) landed 2026-08-02. The progressive JPEG is the one exception
    to "generated through a real Android encoder at test time": no public Android API can request
    progressive JPEG output, so it's generated once via Pillow and inlined as base64 — see
    `DecodeCorpus.writeProgressiveJpeg`'s KDoc. The huge PNG is a hand-rolled streaming `Deflater`
    writer rather than a `Bitmap`, so the *fixture generator itself* never holds a ~244 MB
    ARGB_8888 bitmap in memory.
2b. Suites under `app/src/androidTest/java/com/jpishimwe/yatta/reader/`:

| Test | What it proves that nothing proves today | Status |
|---|---|---|
| `ExifOrientationReaderAndroidTest` | Real EXIF bytes rotate to the right final orientation | ✅ Done |
| `BitmapDownscalerAndroidTest` | Two-pass downscale preserves aspect, picks the right sample size, is not nearest-neighbour | ✅ Done |
| `ZipComicSourceAndroidTest` / `FolderComicSourceAndroidTest` | Real archive → real `SubSamplingImageSource`, correct page order and dimensions | ✅ Done |
| `PdfComicSourceAndroidTest` | Real `PdfRenderer`: page count, render at target size, renderer closed (no leak) | ✅ Done as `AndroidPdfDocumentRendererTest` |
| `PageThumbnailStoreAndroidTest` | Real JPEG output, eviction, byte cap — the OOM regression behind Page Thumbnails v2 | ✅ Done |
| `SpreadCompositorAndroidTest` | Two real bitmaps composite in correct LTR/RTL order | ✅ Done |
| `MemoryBudgetAndroidTest` | Budget derived from a real `ActivityManager` heap class | ❌ Dropped — `computeMemoryBudget` is a pure function, already covered on the JVM (see design doc "Known gaps") |

Mark the huge-image case `@LargeTest` so a fast pass can exclude it.

**Layer 3 — Compose UI flows — 6 of 8 tasks done (2026-08-02); `MetadataMatchSheetContentTest` open**

3a. `YattaTestHarness.kt` (the `setYattaContent` extension above). ✅ Done.
3b. `YattaTestTags` in `ui/designsystem/`. Keep `cover_card` and `reader_page` **byte-identical**:
    `BaselineProfileGenerator` finds them via `By.res(packageName, "cover_card")`, so renaming them
    silently breaks profile generation. Policy: prefer semantics (text / `contentDescription` / role)
    matchers; add a tag only for structural nodes semantics cannot address. ✅ Done — no new tags
    turned out to be needed anywhere in this layer, including the two suites added 2026-08-02.
3c. `LibraryScreenContentTest` — Loading → `LibrarySkeleton`, Loaded → covers, search filtering + live
    match count, empty state, cover tap and long-press callbacks. ✅ Done.
3d. `SeriesDetailScreenContentTest` — grid, hero, match-mode bar and selection. ✅ Done (2026-08-02).
3e. `ReaderScreenContentTest` — page render, chrome toggle, page-grid drag-up, RTL ordering, tracker.
    ✅ Done (2026-08-02). RTL ordering is asserted at the composable-wiring level (recording which
    `(left, right)` indices `loadSpread` is invoked with under each direction) rather than via
    gesture, since `SpreadSlot.displayIndices`'s own left/right swap already has JVM coverage in
    `SpreadLayoutTest` — what was untested was `ReaderScreenContent` threading `state.direction`
    through to it.
3f. `ComicSheetContentTest` (view / act / edit, per-field lock toggle, reset-to-fetched) ✅ Done
    (2026-08-02), `SettingsSheetContentTest` ✅ Done, `MetadataMatchSheetContentTest` ❌ **still
    open** — the search sheet and match-mode grid both gained Layer 5 golden coverage 2026-08-02
    (`MetadataMatchSheetGoldenTest`, `SeriesDetailScreenGoldenTest.matchMode_tabletLandscape`) but
    neither has an interaction test. See test-layer-design.md "Planned suites not yet written".
3g. `GlassModalHostTest` — open/close, back dismissal, and the `hideFromAccessibility` contract while
    a modal is open, which `GlassModalHost.kt` explicitly defers to "on-device behaviour". ✅ Done.
3h. One shared **accessibility sweep**: every actionable node carries a description and meets the
    48 dp target `YattaShapes.action` promises. ✅ Done (2026-08-02) as `AccessibilitySweepTest` —
    description coverage is swept broadly (every clickable node across four loaded screens); the
    48 dp check is scoped to `CoverCard`'s primary action button specifically (the actual
    `YattaShapes.action`/`CoverActionButton` consumer), not every clickable node in the app —
    `PageTracker.kt`'s `GridButton` is a deliberately-documented 44 dp control for floating-glass
    chrome, a second real touch-target convention a blanket sweep would misreport as a defect.

Use `mainClock.autoAdvance = false` for any assertion about motion.

**Layer 4 — Hilt end-to-end — 4a/4b done, 4c abandoned (see below)**

4a. `HiltTestRunner : AndroidJUnitRunner` returning `HiltTestApplication`. ✅ Already in place before
    this pass (`HiltTestRunner.kt`); `DaoTest` / `MigrationTest` / `CbzMetadataWriterTest` re-ran clean
    under it, confirming the runner swap doesn't disturb `ApplicationProvider`-only suites.
4b. `@UninstallModules(DatabaseModule::class)` + in-memory Room. ✅ Done —
    `LibraryRepositoryAndroidTest` (6 tests: multi-root union queries never leak, `addLibraryRoot`
    idempotency, `getLibraryForSeries` resolves the *owning* root, mark-read/unread at comic and series
    scope), `AppSettingsStoreAndroidTest` (3 tests: defaults on a clean file, write-then-read-back, and
    a second independent `DataStore` instance over the *same file* observing what the first wrote — the
    two instances are never simultaneously active, since DataStore hard-crashes on that; the second is
    scope-cancelled-and-joined before the first is ever touched), `MetadataWriteWorkerTest` (1 test: a
    real CBZ's `ComicInfo.xml` round-trips through the worker with a locked field honoured and an
    unlocked one overwritten), `ConvertComicWorkerTest` (2 tests: real CBT and CB7 archives, built with
    real encoders, repack to byte-identical CBZ entries in place). `ComicSettingsStoreAndroidTest` was
    dropped from scope — not in the task's own prioritized suite list, and `AppSettingsStoreAndroidTest`
    already proves the DataStore-persistence pattern once. Each `@UninstallModules` test nests its own
    `TestDatabaseModule` (Hilt only scopes a replacement module to the test class it's nested inside);
    the four bindings' actual construction is factored into shared `di/TestDatabaseSupport.kt` — Room
    in-memory, a test `WorkManager` initialized via `WorkManagerTestInitHelper` (needed because other
    `@HiltWorker` classes' own dependency graphs, e.g. `MetadataWriteWorker`'s `ScanRepository`, still
    resolve `WorkManager` eagerly even when a given test never calls it), and a scratch thumbnails dir.
4c. **`StubDocumentsProvider` — attempted, abandoned. The scanner's tree walk remains uncovered.**
    A real `android.provider.DocumentsProvider` subclass was written and registered in a new
    `app/src/androidTest/AndroidManifest.xml`, backed by a real temp directory of real CBZ files. It
    does not work, for two independent, unavoidable platform reasons (confirmed on-device via GMD,
    not theorized):
    1. `DocumentsProvider.attachInfo()` unconditionally throws
       `SecurityException: Provider must be protected by MANAGE_DOCUMENTS` unless the `<provider>` tag
       declares `android:permission="android.permission.MANAGE_DOCUMENTS"` — and that permission is
       `protectionLevel="signature|privileged"`, grantable only to platform-signed or privileged-system
       apps. A normal debug-signed test APK can never hold it; declaring it on the tag would only move
       the failure to the *caller* side, since the test code doesn't hold it either.
    2. Independently: the `<provider>` (declared in the androidTest manifest) is hosted in a genuinely
       separate OS process **and UID** (`com.jpishimwe.yatta.test`, confirmed via distinct PIDs in
       logcat) from the instrumented test code (`com.jpishimwe.yatta`) — despite both running under one
       `am instrument` session. Even a plain `ContentProvider` sidestepping problem 1 would still need
       to hand a temp-directory path across that process boundary (a `companion object var` doesn't
       cross processes) and then read files from a *different app's* sandboxed private storage, which
       Android's per-UID filesystem permissions block outright.
    Both are hard platform constraints, not flakiness — pursuing further would mean a rooted/privileged
    emulator image and hand-editing system permission allowlists, explicitly out of proportion for this
    task and arguably in tension with "no change to app runtime behaviour." Per the plan's own
    instruction, this was stopped rather than pushed through: `StubDocumentsProvider.kt`,
    `LibraryScanWorkerAndroidTest.kt`, and the androidTest manifest were all **removed** rather than
    left in a permanently-failing or `@Ignore`d state, since a dead file implies coverage that doesn't
    exist. **`LibraryScanWorker.walkTree` has no automated coverage of any kind after this pass** —
    Phase 2 onward (metadata collection, series grouping, cover extraction) is also untested in
    isolation, since every phase after the walk is private and only reachable through the same
    `doWork()` the walk gates; there is no seam to exercise "everything below the walk" without either
    a working SAF fixture (blocked, above) or a production refactor to inject a fake tree-walker, which
    is outside this task's authorized scope (the plan's only sanctioned production-adjacent change for
    4c was the test-only provider itself, not a new testability seam in `LibraryScanWorker`).

**Layer 5 — visual regression**

5a. Enable preview-test generation; record the first goldens via CI; measure total bytes against the
    ~40 MB budget and curate. ✅ Done — 41 goldens / 438 KB; the budget turned out not to bind (see
    above), so no curation was needed.
5b. Hand-written goldens for states previews don't reach: `LibrarySkeleton`, error states, match mode,
    a stacked modal. ✅ **Done (2026-08-02).** Task 1 added `LibraryScreenContent`'s `Loading` (the
    actual `LibrarySkeleton`) and `Empty` states at the primary qualifier. The follow-up pass closed
    the rest: `ComicSheetUiState.Error`/`ReaderUiState.Error` (the two named error states with
    dedicated UI), match mode (`MetadataMatchSheetGoldenTest` for the search sheet,
    `SeriesDetailScreenGoldenTest.matchMode_tabletLandscape` for the grid half), and a stacked modal
    (`GlassModalHostGoldenTest`, built from two real `YattaActionSheet`s composed at once — see
    test-layer-design.md's design decisions for why there's no single named production flow to
    golden instead).
5c. Curated multi-qualifier subset (~6 adaptive screens). ✅ Done — 6 screens/composables
    (`LibraryScreenContent`, `SeriesDetailScreenContent`, `ReaderScreenContent`,
    `RecentlyAddedScreenContent`, `ComicSheetContent`, `SettingsSheetContent`) at up to three device
    qualifiers each (tablet landscape / tablet portrait / phone), landing 19 new goldens under
    `app/src/test/java/com/jpishimwe/yatta/roborazzi/*GoldenTest.kt`.
5d. Coil determinism: 19 `AsyncImage` call sites and no preview handler today — provide
    `LocalAsyncImagePreviewHandler` returning a deterministic painter, or goldens will flap. ✅ Done,
    and reused (not duplicated) by Task 1's hand-written goldens via `YattaDeterministicPreviewContent`.
5e. Goldens in `app/src/test/screenshots/`, marked binary in `.gitattributes`. ✅ Done.

**Layer 6 — CI**

6a. `verify.yml`: `./gradlew verifyRoborazzi` after the unit-test step, uploading the compare report on
    failure.
6b. `record-goldens.yml`: `workflow_dispatch`, `ubuntu-latest`, `recordRoborazzi`, commits the PNGs.
    Needs `permissions: contents: write` — every existing workflow is `contents: read`, so this is a
    deliberate, isolated exception; uploading an artifact to commit by hand is the fallback.
6c. ❌ **Abandoned — the emulator does not boot on this repo's runners** (four attempts, two
    mechanisms; see [[test-layer-design]] Known gaps). Originally:
    `instrumented.yml`: `workflow_dispatch` + nightly `schedule` on `ubuntu-latest` (KVM), running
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
