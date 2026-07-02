package com.jpishimwe.yatta.data.scan

import android.content.ContentResolver
import android.net.Uri

/**
 * A library added before the picker requested [android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION]
 * (see `LibraryScreen`'s `treePicker`) holds only a **read** grant — write-back (`CbzMetadataWriter`,
 * and `ConvertComicWorker`'s in-place overwrite) needs a one-time folder re-pick to gain write access.
 * There is no other recovery path (Decision 1 of the metadata-fetch plan): SAF grants can't be
 * upgraded retroactively, only replaced by picking the tree again.
 */
object SafPermissions {
    fun hasWritePermission(
        contentResolver: ContentResolver,
        rootUri: Uri,
    ): Boolean =
        contentResolver.persistedUriPermissions.any {
            it.uri == rootUri && it.isWritePermission
        }
}
