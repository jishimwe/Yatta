package com.jpishimwe.yatta.data.scan

import android.content.Context
import androidx.core.net.toUri
import com.jpishimwe.yatta.data.InstallState
import com.jpishimwe.yatta.data.RestoreDetector
import com.jpishimwe.yatta.model.GrantLossCause
import com.jpishimwe.yatta.model.LibraryHealth
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Answers whether each watched root is still openable. Runs on **every** library load rather than
 * only after a detected restore, because the two most common causes — the user revoking the grant
 * in system Settings, and a volume being unmounted — leave nothing to detect afterwards.
 *
 * Cheap enough to do inline: `persistedUriPermissions` is an in-memory system call, not IO.
 */
@Singleton
class LibraryHealthChecker
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val restoreDetector: RestoreDetector,
    ) {
        suspend fun health(rootUri: String): LibraryHealth {
            val uri = runCatching { rootUri.toUri() }.getOrNull() ?: return grantMissing()
            return if (SafPermissions.hasReadGrant(context.contentResolver, uri)) {
                LibraryHealth.Healthy
            } else {
                grantMissing()
            }
        }

        private suspend fun grantMissing(): LibraryHealth.GrantMissing =
            LibraryHealth.GrantMissing(
                cause =
                    if (restoreDetector.detect() == InstallState.Restored) {
                        GrantLossCause.RestoredFromBackup
                    } else {
                        GrantLossCause.Unknown
                    },
            )
    }
