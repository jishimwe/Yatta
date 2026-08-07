package com.jpishimwe.yatta.data

import android.content.Context
import com.jpishimwe.yatta.data.local.LibraryDao
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** How this process's data came to exist. Only ever used to choose wording — see [LibraryHealth]. */
enum class InstallState {
    /** Nothing was here: a genuinely new install, or one whose data the user cleared. */
    Fresh,

    /** Rows existed before this install ever ran, so they arrived by restore. */
    Restored,

    /** A normal launch of an install that has run before. */
    Established,
}

/**
 * Distinguishes "this data arrived by restore" from a normal launch, so a grantless library can say
 * *why* rather than just *that*.
 *
 * The mechanism is a sentinel in [Context.getNoBackupFilesDir] — a directory the platform excludes
 * from backup **by definition**, so the sentinel is the one thing that cannot ride along with a
 * restore. Rows present + sentinel absent therefore means the rows were restored.
 *
 * Chosen over `BackupAgent.onRestoreFinished()`, which works but costs an `android:backupAgent`
 * declaration and a subclass carrying two unused abstract overrides, purely for a callback.
 *
 * The result is **not** the enforcement mechanism: `LibraryHealthChecker` gates on the live grant
 * check, because revocation and an unmounted volume produce no sentinel signal at all.
 */
@Singleton
class RestoreDetector
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val libraryDao: LibraryDao,
    ) {
        private val mutex = Mutex()
        private var cached: InstallState? = null

        /**
         * Memoised per process. Must be called **early** — before the user can add a library —
         * or a fresh install that later gains a root would classify as [InstallState.Restored].
         * `LibraryViewModel.init` is the call site.
         */
        suspend fun detect(): InstallState =
            mutex.withLock {
                cached ?: withContext(Dispatchers.IO) {
                    val marker = File(context.noBackupFilesDir, MARKER_NAME)
                    val state = classifyInstall(marker.exists(), libraryDao.count() > 0)
                    runCatching { marker.createNewFile() }
                    state
                }.also { cached = it }
            }

        private companion object {
            const val MARKER_NAME = "install.marker"
        }
    }

/** The decision itself, split out so it is testable without a filesystem or a database. */
fun classifyInstall(
    markerExists: Boolean,
    hasLibraries: Boolean,
): InstallState =
    when {
        markerExists -> InstallState.Established
        hasLibraries -> InstallState.Restored
        else -> InstallState.Fresh
    }
