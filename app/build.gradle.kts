plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.kover)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.roborazzi)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Local/dev fallback versionCode — must stay above the highest versionCode ever installed on a
// dev device (currently 6, from the last committed literal) so `adb install -r` never gets
// rejected for a numeric downgrade. See defaultConfig below for the full explanation.
val devVersionCodeFallback = 1000

// A short git SHA, computed once at configuration time, exposed to app code as
// BuildConfig.GIT_SHA (settings-about-plan.md) — About row + #41 (crash-visibility) both read it.
// providers.exec runs the process when queried (i.e. at .get() below); isIgnoreExitValue avoids
// throwing on a bad exit code (git writes errors to stderr, not stdout, so a bad exit still leaves
// stdout empty — .ifEmpty { "unknown" } catches that). The outer try/catch is what actually catches
// a missing `git` binary (the process failing to start) — a build in a `.git`-less tree falls back
// to "unknown" either way.
val gitSha: String =
    try {
        providers
            .exec {
                commandLine("git", "rev-parse", "--short=8", "HEAD")
                isIgnoreExitValue = true
            }.standardOutput.asText
            .get()
            .trim()
            .ifEmpty { "unknown" }
    } catch (e: Exception) {
        "unknown"
    }

// Profile generation only ever runs explicitly (./gradlew :baselineprofile:generateBaselineProfile
// against the physical tablet) — never automatically as part of assembleRelease, since CI has no
// connected device and the committed baseline-prof.txt is what release builds package as-is.
baselineProfile {
    automaticGenerationDuringBuild = false
}

// Release signing — read from environment variables (set by you locally before a signed build, or
// by CI from secrets in .github/workflows/release.yml). No persistent local file: local signed
// builds are the exception here, not the daily loop — see ship-to-device-design.md.
val releaseKeystorePath = System.getenv("RELEASE_KEYSTORE_PATH")

// Fail loudly — but only for release-assembling tasks — when the env var is missing, instead of
// silently falling back to an unsigned/debug-keyed release APK. Exact task paths only: the
// Baseline Profile plugin's synthesized "nonMinifiedRelease"/"benchmarkRelease" variants also end
// in "Release" but aren't the production release artifact and don't need this signing config.
gradle.taskGraph.whenReady {
    val releaseAssemblyRequested =
        allTasks.any { task ->
            task.path == ":app:assembleRelease" || task.path == ":app:bundleRelease"
        }
    if (releaseAssemblyRequested && releaseKeystorePath == null) {
        throw GradleException(
            "Release signing config missing: set RELEASE_KEYSTORE_PATH, " +
                "RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS, and RELEASE_KEY_PASSWORD before " +
                "building a release. See docs/features/ship-to-device/ship-to-device-design.md.",
        )
    }
}

android {
    namespace = "com.jpishimwe.yatta"
    compileSdk {
        version =
            release(37) {
                minorApiLevel = 0
            }
    }

    defaultConfig {
        applicationId = "com.jpishimwe.yatta"
        minSdk = 34
        targetSdk = 36

        // The pushed git tag is the sole source of truth for the release version — see
        // release.ps1 / .github/workflows/release.yml, which compute VERSION_CODE/VERSION_NAME
        // from the tag and pass them in as env vars. Neither is set for local assembleDebug /
        // assembleRelease or CI's verify.yml, so devVersionCodeFallback is what those get.
        // It must only ever increase, never decrease, if touched again later — it has to stay
        // above the highest versionCode already installed on any dev device (an install with a
        // lower versionCode is rejected without an uninstall, which loses local app data).
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: devVersionCodeFallback
        versionName = System.getenv("VERSION_NAME") ?: "dev"

        // HiltTestRunner swaps in HiltTestApplication so @HiltAndroidTest suites can inject —
        // see the KDoc on HiltTestRunner for the WorkManager trap this runner does NOT solve.
        testInstrumentationRunner = "com.jpishimwe.yatta.HiltTestRunner"
        // Orchestrator (below) runs each test in its own process; clearPackageData wipes app
        // storage between them too, so Room DBs / DataStore files from one test can't leak
        // into the next.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"

        // Custom BuildConfig field alongside the VERSION_NAME/VERSION_CODE/BUILD_TYPE buildConfig
        // already generates for free. Falls back to "unknown" when git is unavailable (see gitSha
        // above) rather than failing the build — a build.gradle.kts change never depends on git
        // being present. #41 (crash-visibility) also consumes this field once it lands Diagnostics.
        buildConfigField("String", "GIT_SHA", "\"$gitSha\"")
    }

    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    lint {
        abortOnError = true
        warningsAsErrors = true
        checkTestSources = true
        // compileSdk tracks the latest stable release for early API access; targetSdk stays one
        // behind until Play's own targetSdk deadline forces it up. The gap is deliberate, not a
        // stale bump — silence the warning rather than re-litigate it every audit.
        disable += "OldTargetApi"
        // Dependency version updates are already tracked weekly by .github/dependabot.yml; keeping
        // these enabled drowns real Compose/Android findings in 40+ version notices.
        disable += listOf("AndroidGradlePluginVersion", "GradleDependency", "NewerVersionAvailable")
        // Cosmetic Kotlin KTX extension suggestions (e.g. String.toUri, createBitmap) — not bugs.
        disable += "UseKtx"
    }
    @Suppress("UnstableApiUsage")
    testOptions {
        unitTests.isReturnDefaultValues = true
        // Required by Robolectric — without it, resource-touching code (string/drawable
        // resolution, AndroidManifest-driven theme lookups) fails to resolve under testDebugUnitTest.
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.useJUnitPlatform()
            // Roborazzi's own startup check recommends this for Robolectric 4.12.2+: without it,
            // captured images can lose fidelity (a blank/garbled PixelCopy read-back).
            it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware"
        }

        // Each instrumented test gets its own process + cleared app state (paired with
        // clearPackageData above) — without this, Room DBs and DataStore files bleed between
        // tests that share a process, which is exactly what the Hilt end-to-end suites
        // (Layer 4) depend on being clean.
        execution = "ANDROIDX_TEST_ORCHESTRATOR"

        // Gradle Managed Devices — CI/local emulators Gradle provisions, boots, and tears down
        // itself, so "no device attached" is no longer an excuse not to run the instrumented
        // suites. Tablet-shaped profiles because Yatta is tablet-first.
        managedDevices {
            localDevices {
                create("pixelTabletApi34") {
                    // Primary profile: matches minSdk 34, so this is the floor the app must
                    // actually run on, not just compile against.
                    device = "Pixel Tablet"
                    // Deprecated `apiLevel` was removed in AGP 9's managed-device DSL in favour
                    // of `sdkVersion` (confirmed by reading gradle-api-9.0.1-sources.jar —
                    // ManagedVirtualDevice exposes device/sdkVersion/systemImageSource/
                    // require64Bit/pageAlignment). Most tutorials predate this and still show
                    // apiLevel, which no longer compiles.
                    sdkVersion = 34
                    // "aosp-atd" = Automated Test Device: a headless-optimised system image
                    // built for CI, boots faster and skips UI chrome the GMD run never needs.
                    systemImageSource = "aosp-atd"
                    require64Bit = true
                }
                create("pixelTabletApi36") {
                    // Secondary profile: top of the supported range (targetSdk 36). Exercises
                    // the same journeys against the newest platform behaviour.
                    device = "Pixel Tablet"
                    sdkVersion = 36
                    // No confirmed aosp-atd image at API 36 as of this writing; falls back to
                    // the standard (non-ATD) aosp image, which is slower to boot but available.
                    systemImageSource = "aosp"
                    require64Bit = true
                }
            }
            groups {
                // Single target for `tabletsGroupDebugAndroidTest` — runs both profiles in one
                // command, e.g. from CI's nightly instrumented workflow.
                create("tablets") {
                    targetDevices.add(allDevices["pixelTabletApi34"])
                    targetDevices.add(allDevices["pixelTabletApi36"])
                }
            }
        }
    }

    // `room.schemaLocation` (above) exports one JSON file per version under `app/schemas/` —
    // but exporting them to disk isn't enough on its own. `MigrationTestHelper` (used by
    // `MigrationTest`) loads a version's schema from the *test APK's assets* at
    // `createDatabase()`/`runMigrationsAndValidate()` time, and without an explicit assets
    // source dir pointing at `app/schemas/`, none of that exported JSON ever reaches the
    // androidTest APK. Left unwired, every migration test fails at the first line with
    // `FileNotFoundException: Cannot find the schema file in the assets folder.` — this bit
    // real instrumented runs on-device before it was noticed.
    //
    // `android.sourceSets` is a plain NamedDomainObjectContainer<AndroidSourceSet>, not a Gradle
    // extension, so the Kotlin DSL generates no type-safe `main { }` / `androidTest { }` accessor
    // for it — both blocks below must use `getByName(...)` rather than a bare block.
    sourceSets {
        // The repo-root `licenses/` directory (not an app-module copy) is the app's one
        // established vendoring location (docs/dependencies.md) — wiring it in directly means a
        // newly vendored license only ever needs adding in one place. AGP merges an assets
        // source dir's *contents* at the assets root regardless of where the dir sits on disk
        // (confirmed against this repo's own `schemas/` wiring below), so the three files land at
        // runtime as `context.assets.open("bricolage-grotesque-OFL.txt")` etc. — no `licenses/`
        // prefix.
        getByName("main") {
            assets.srcDirs(files("$rootDir/licenses"))
        }
        getByName("androidTest") {
            assets.srcDirs(files("$projectDir/schemas"))
        }
    }
}

// Enforce zero Kotlin warnings on production compilations (debug + release). Test compilations are
// excluded for now because migrating the 24 `createComposeRule` call sites to the v2 API swaps
// UnconfinedTestDispatcher for StandardTestDispatcher and belongs in its own dedicated pass.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    if (!name.contains("Test")) {
        compilerOptions {
            allWarningsAsErrors = true
        }
    }
}

detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    baseline.set(rootProject.file("config/detekt/baseline.xml"))
}

kover {
    reports {
        filters {
            excludes {
                annotatedBy(
                    "androidx.compose.ui.tooling.preview.Preview",
                    "javax.annotation.processing.Generated",
                )
                classes(
                    "*.BuildConfig",
                    "*.R",
                    "*.R$*",
                    "*_Factory*",
                    "*_HiltModules*",
                    "*_MembersInjector*",
                    "*_Impl*",
                    "hilt_aggregated_deps.*",
                    "dagger.hilt.*",
                )
            }
        }
    }
}

// Roborazzi's preview-scanner integration: turns every @Preview under ui/ into a Robolectric
// screenshot test with zero per-screen authoring — Layer 5 of the test-layer plan. Layer 0b only
// wires this up and runs the spike (`recordRoborazzi`) to measure output size / Haze blur support /
// Coil determinism before any golden is curated and committed.
roborazzi {
    // Layer 5e of the test-layer plan: goldens live under version control at
    // app/src/test/screenshots/ rather than Roborazzi's default app/build/outputs/roborazzi/
    // (which is gitignored — app/.gitignore's `/build` — so nothing there would ever survive to be
    // committed by record-goldens.yml). This is the `roborazzi.outputDir` Gradle-extension
    // property, not a `gradle.properties` key — the plugin always wins that one over any
    // `-Proborazzi.output.dir=` set on the command line.
    outputDir.set(layout.projectDirectory.dir("src/test/screenshots"))
    @Suppress("OPT_IN_USAGE")
    generateComposePreviewRobolectricTests {
        enable = true
        packages = listOf("com.jpishimwe.yatta.ui")
        // All 41 @Preview functions under ui/ are private (style-guide convention); the scanner
        // silently generates zero tests without this — no production visibility change needed.
        includePrivatePreviews = true
        // The generated tests hardcode `@Config(sdk = [33])` by default (confirmed by decompiling
        // GenerateComposePreviewRobolectricTestsExtension.class: its own convention is
        // `robolectricConfig.convention(mapOf("sdk" to "[33]"))`), which is below this project's
        // minSdk 34 and fails every test at runtime with a PackageParserException. The value is
        // string-interpolated verbatim into `@Config(sdk = $value)`, so the bracket form is
        // required — a bare "34" emits an Int scalar where Kotlin needs an IntArray and fails to
        // compile. Mirroring the plugin's own default format with 34 in place of 33 fixes both.
        robolectricConfig.put("sdk", "[34]")
        // Task 2 of the test-layer plan: a custom ComposePreviewTester (test/.../roborazzi/
        // YattaComposePreviewTester.kt) wraps every captured preview in a CompositionLocalProvider
        // that swaps in a deterministic, obviously-synthetic Coil image handler — otherwise the
        // 19 AsyncImage call sites across the design system hit the real ImageLoader and flap.
        testerQualifiedClassName = "com.jpishimwe.yatta.roborazzi.YattaComposePreviewTester"
        // Required whenever includePrivatePreviews is combined with a custom tester (Roborazzi's
        // own AndroidGeneratePreviewTestsConfigurator throws a config-time error otherwise) — our
        // tester doesn't override testParameters(), so it already reads scanOptions (packages/
        // includePrivatePreviews) via AndroidComposePreviewTester's default options() unchanged;
        // this flag only satisfies that validation.
        useScanOptionParametersInTester = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    // Compose (BOM-managed)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    // Compose Adaptive (tablet/phone/foldable)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)

    // Navigation
    implementation(libs.androidx.navigation.compose)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Room
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // DataStore
    implementation(libs.androidx.datastore.preferences)

    // WorkManager (ktx for CoroutineWorker)
    implementation(libs.androidx.work.runtime.ktx)

    // Images / rendering
    implementation(libs.coil.compose)
    implementation(libs.telephoto.zoomable.image.coil3)
    implementation(libs.telephoto.sub.sampling.image)
    implementation(libs.androidx.palette)

    // Haze — backdrop blur for reader chrome (SDK 34 → always hardware RenderEffect path)
    implementation(libs.haze)
    implementation(libs.haze.materials)

    // Baseline Profile — applies the bundled profile on first run / next background dexopt
    // (required on a sideloaded install since there's no Play cloud-profile delivery)
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    // Archive formats — random-access ZIP/7z/TAR (CBZ/CB7/CBT) behind ComicSource
    implementation(libs.commons.compress)
    // XZ Java — LZMA2 decompressor required by SevenZFile (optional dep in commons-compress POM)
    implementation(libs.xz)
    // junrar — RAR4 read-only (CBR); pure-Java, no proprietary encoder
    implementation(libs.junrar)

    // Metadata fetch — MangaDex network client (Retrofit + kotlinx.serialization)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    debugImplementation(libs.okhttp.logging.interceptor)
    // Coil network component — lets the default singleton ImageLoader fetch http(s) cover URLs
    implementation(libs.coil.network.okhttp)

    // Unit tests
    // kxml2: XmlPullParser impl for ComicInfoParserTest (Android stubs don't include it)
    testImplementation(libs.kxml2)
    testImplementation(libs.junit5.api)
    testRuntimeOnly(libs.junit5.engine)
    testRuntimeOnly(libs.junit5.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.konsist)
    detektPlugins(libs.compose.rules.detekt)

    // Robolectric + Roborazzi — JVM screenshot testing (test-layer plan, Layer 0b/5). These are
    // JUnit 4 (@RunWith(RobolectricTestRunner::class)); the vintage engine below lets them run
    // under the same useJUnitPlatform() as the rest of the JUnit 5 suite.
    testImplementation(libs.junit)
    testRuntimeOnly(libs.junit5.vintage.engine)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.roborazzi.compose.preview.scanner.support)
    testImplementation(libs.composable.preview.scanner.android)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    // androidx.concurrent:concurrent-futures — constraint, not a dependency. `work-runtime` puts
    // 1.1.0 on debugRuntimeClasspath; `androidx.test.ext:junit` 1.3.0 and `work-testing` pull 1.2.0
    // onto androidTestRuntimeClasspath. AGP resolves those two classpaths consistently, so the
    // divergence fails the build ("Component is the target of multiple version constraints with
    // conflicting requirements") on any task that resolves the androidTest runtime — which is why
    // it surfaces at :generateDebugAndroidTestLintModel while assembleDebug and the unit tests are
    // green. Raising both classpaths to 1.2.0 is what makes them agree; a constraint does that
    // without adding a direct dependency on a module the app never calls.
    constraints {
        implementation(libs.androidx.concurrent.futures)
        implementation(libs.androidx.concurrent.futures.ktx)
    }

    // Instrumented tests
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    // Hilt in instrumented tests — HiltTestRunner + @HiltAndroidTest + this test-scoped compiler
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.android.compiler)
    // TestListenableWorkerBuilder — see HiltTestRunner's KDoc for why WorkManager's singleton
    // can't be used directly under HiltTestApplication
    androidTestImplementation(libs.androidx.work.testing)
    // Runs each instrumented test in its own process with cleared app state (paired with
    // execution = "ANDROIDX_TEST_ORCHESTRATOR" and clearPackageData above)
    androidTestUtil(libs.androidx.test.orchestrator)
    // Writes genuine EXIF orientation into a real JPEG for ExifOrientationReaderAndroidTest
    // (test-layer plan Task 2b). Not used by app code — ExifOrientationReader stays dependency-free.
    androidTestImplementation(libs.androidx.exifinterface)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.leakcanary.android)
    debugImplementation(libs.androidx.customview.poolingcontainer)
}
