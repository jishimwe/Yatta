package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Whether the storage volume behind a SAF URI is currently mounted.
 *
 * Exists because neither of the two obvious signals answers it (#47). A persisted URI grant survives
 * its volume being ejected, so `SafPermissions.hasReadGrant` still reports success; and the failure
 * the provider raises on open arrives as an `IllegalArgumentException` whose remote
 * `FileNotFoundException` has been flattened into the *message* by
 * `DatabaseUtils.readExceptionFromParcel` — no cause is set, so walking the cause chain finds
 * nothing either. Asking the platform which volumes are mounted is the one reliable answer, and it
 * costs no IO.
 *
 * Shared by [LibraryHealthChecker] (to mark a root unreachable) and the reader (to say *why* a comic
 * would not open) so both speak from the same fact.
 */
@Singleton
class VolumeAvailability
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        /**
         * `true` whenever the question doesn't apply — a non-`ExternalStorageProvider` URI (a cloud
         * provider has no volume), an unreadable document id, or internal storage. This can only
         * ever *add* a diagnosis, never turn a working root or comic unhealthy on a bad parse.
         */
        fun isMounted(uri: Uri): Boolean {
            if (uri.authority != TreeUriVolume.EXTERNAL_STORAGE_AUTHORITY) return true
            val volume = TreeUriVolume.volumeOf(documentIdOf(uri)) ?: return true
            if (TreeUriVolume.isPrimary(volume)) return true

            val storageManager = context.getSystemService(StorageManager::class.java) ?: return true
            return storageManager.storageVolumes.any { candidate ->
                candidate.uuid?.equals(volume, ignoreCase = true) == true &&
                    candidate.state == Environment.MEDIA_MOUNTED
            }
        }

        /**
         * The document id, whichever shape the URI is. A library root is a *tree* URI; a comic is a
         * document URI built from that tree, and only the latter answers to
         * [DocumentsContract.getDocumentId]. Both encode the same volume token.
         */
        private fun documentIdOf(uri: Uri): String? =
            runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()
                ?: runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
    }
