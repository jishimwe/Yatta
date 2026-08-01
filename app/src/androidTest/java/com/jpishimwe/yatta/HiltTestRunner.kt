package com.jpishimwe.yatta

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/**
 * Swaps in [HiltTestApplication] so `@HiltAndroidTest` instrumented suites can inject. Set as
 * `testInstrumentationRunner` in `app/build.gradle.kts`.
 *
 * **The trap this does NOT solve, written down because it will otherwise cost someone an
 * afternoon:** [com.jpishimwe.yatta.YattaApplication] implements `Configuration.Provider` for
 * WorkManager, and `app/src/main/AndroidManifest.xml` deliberately removes
 * `WorkManagerInitializer` from `androidx.startup.InitializationProvider` — the app relies on
 * `Configuration.Provider` (fed by Hilt's `HiltWorkerFactory`) to initialize WorkManager lazily
 * instead. `HiltTestApplication` does neither of those things, so any test that calls
 * `WorkManager.getInstance(context)` under this runner will throw
 * `WorkManager is not initialized properly`. Worker tests must instead build the worker directly
 * with `TestListenableWorkerBuilder`, supplying an injected `HiltWorkerFactory` — never reach for
 * the WorkManager singleton in an instrumented test.
 *
 * `DaoTest` / `MigrationTest` / `CbzMetadataWriterTest` only use `ApplicationProvider` (not Hilt),
 * so this runner swap doesn't change their behaviour — but they still run under it, since it's
 * the one runner configured for the whole `androidTest` source set.
 */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(
        cl: ClassLoader?,
        className: String?,
        context: Context?,
    ): Application = super.newApplication(cl, HiltTestApplication::class.java.name, context)
}
