package com.jpishimwe.yatta.data.scan

import android.content.ContentResolver
import android.net.Uri

/**
 * A library added before the picker requested [android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION]
 * (see `LibraryScreen`'s `treePicker`) holds only a **read** grant — write-back (`CbzMetadataWriter`,
 * and `ConvertComicWorker`'s in-place overwrite) needs a one-time folder re-pick to gain write access.
 * There is no other recovery path (Decision 1 of the metadata-fetch plan): SAF grants can't be
 * upgraded retroactively, only replaced by picking the tree again.
 *
 * The same is true of losing a grant outright, which is what [hasReadGrant] answers. A persisted
 * grant belongs to the *install*, not to the app's data: it dies on uninstall, on the user revoking
 * it in system Settings, and on the volume it points at being unmounted. Room rows survive all
 * three, so a library can look complete and open nothing — see [[saf-grant-recovery-plan]].
 */
object SafPermissions {
    fun hasWritePermission(
        contentResolver: ContentResolver,
        rootUri: Uri,
    ): Boolean =
        contentResolver.persistedUriPermissions.any {
            it.uri == rootUri && it.isWritePermission
        }

    /**
     * Whether this install can still *read* [rootUri]. The check is deliberately against the
     * persisted-grant table rather than a trial open: an unmounted volume and a revoked grant both
     * need reporting, and only the grant table answers without IO.
     */
    fun hasReadGrant(
        contentResolver: ContentResolver,
        rootUri: Uri,
    ): Boolean =
        contentResolver.persistedUriPermissions.any {
            it.uri == rootUri && it.isReadPermission
        }
}
