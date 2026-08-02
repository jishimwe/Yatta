package com.jpishimwe.yatta.di

import android.content.Context
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.jpishimwe.yatta.data.local.YattaDatabase
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared plumbing for Hilt androidTest suites that `@UninstallModules(DatabaseModule::class)`.
 *
 * Dagger requires the replacement module to satisfy **every** binding [DatabaseModule] normally
 * provides — not only the ones an individual test happens to touch — because other `@HiltWorker`
 * classes elsewhere in the app (e.g. `MetadataWriteWorker`'s `ScanRepository` → `WorkManager`,
 * `ConvertComicWorker`'s own `WorkManager` field) still need those bindings to be resolvable for
 * the whole generated test component to compile, even when a given test never builds those
 * workers. Hilt only scopes a `@Module` to one test when it's nested *inside* that
 * `@HiltAndroidTest` class, so each such test class ends up declaring its own small
 * `TestDatabaseModule` — this object exists so the four bindings' actual construction isn't
 * retyped in every file.
 */
object TestDatabaseSupport {
    private val workManagerInitialized = AtomicBoolean(false)

    fun inMemoryDatabase(context: Context): YattaDatabase =
        Room
            .inMemoryDatabaseBuilder(context, YattaDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    /**
     * Initializes WorkManager's test singleton exactly once per process. [DatabaseModule]'s real
     * `provideWorkManager` calls `WorkManager.getInstance(context)`, which throws under
     * [com.jpishimwe.yatta.HiltTestApplication] (see the [com.jpishimwe.yatta.HiltTestRunner]
     * KDoc) until a test WorkManager has been installed — this is the sanctioned
     * `androidx.work.testing` escape hatch for that, not the raw production singleton the runner's
     * KDoc warns off. The worker actually **under test** is still always built via
     * `TestListenableWorkerBuilder` + the injected `HiltWorkerFactory`; this only satisfies the
     * *other* Hilt-provided classes (like `ScanRepository`) a worker's constructor eagerly builds.
     */
    fun workManager(context: Context): WorkManager {
        if (workManagerInitialized.compareAndSet(false, true)) {
            WorkManagerTestInitHelper.initializeTestWorkManager(
                context,
                Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
            )
        }
        return WorkManager.getInstance(context)
    }

    fun thumbnailsDir(context: Context): File =
        File(context.cacheDir, "test-thumbs").apply { mkdirs() }
}
