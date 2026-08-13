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
 * grant belongs to the *install*, not to the app's data: it dies on uninstall and on the user
 * revoking it in system Settings. Room rows survive both, so a library can look complete and open
 * nothing — see [[saf-grant-recovery-plan]].
 *
 * It does **not** die when the volume it points at is unmounted — that was asserted here for months
 * and disproved on device (#47): eject a card and the grant stays in the table, so this check alone
 * reports a healthy root that opens nothing. `LibraryHealthChecker` pairs it with a volume probe for
 * exactly that reason.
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
     * Whether this install still holds a read grant on [rootUri]. Deliberately the grant table
     * rather than a trial open — it answers without IO — but note what that scopes it to: it reports
     * a *revoked* grant, and cannot report a root that is unreachable for any other reason. Callers
     * that need "can I actually open this" must ask something further.
     */
    fun hasReadGrant(
        contentResolver: ContentResolver,
        rootUri: Uri,
    ): Boolean =
        contentResolver.persistedUriPermissions.any {
            it.uri == rootUri && it.isReadPermission
        }
}
