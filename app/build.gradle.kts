plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.androidx.baselineprofile)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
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
            release(36) {
                minorApiLevel = 1
            }
    }

    defaultConfig {
        applicationId = "com.jpishimwe.yatta"
        minSdk = 34
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
    }
    lint {
        abortOnError = false
    }
    @Suppress("UnstableApiUsage")
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.all {
            it.useJUnitPlatform()
        }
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
    implementation(libs.androidx.compose.material.icons.extended)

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

    // Instrumented tests
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.customview.poolingcontainer)
}
