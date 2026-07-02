package com.jpishimwe.yatta.data.scan

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log

private const val TAG = "ArchiveWriteBack"

/**
 * Copies a rewritten temp file back over a SAF document URI in place, via
 * `openOutputStream(uri, "wt")` — the temp-then-replace scaffold shared by
 * [ConvertComicWorker] (repack-to-CBZ) and `CbzMetadataWriter` (`ComicInfo.xml` write-back).
 *
 * **Not atomic**: a crash mid-copy can leave the original truncated. The original is read fully
 * into [tempFile] *before* this call (by the caller), so this is the only window where data can be
 * lost — an accepted trade-off, same as [ConvertComicWorker] already took.
 */
object ArchiveWriteBack {
    fun replaceInPlace(
        contentResolver: ContentResolver,
        uri: Uri,
        tempFile: java.io.File,
    ): Boolean {
        val wroteAny =
            runCatching {
                contentResolver.openOutputStream(uri, "wt")?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out) }
                } != null
            }.getOrElse { e ->
                Log.e(TAG, "Write-back failed for $uri", e)
                false
            }
        if (!wroteAny) return false

        // Some SAF providers have historically mishandled truncating write modes — fail loudly
        // on a short write rather than leave a corrupt tail silently in place.
        val reportedSize = querySize(contentResolver, uri)
        if (reportedSize != null && reportedSize != tempFile.length()) {
            Log.e(
                TAG,
                "Write-back size mismatch for $uri: reported=$reportedSize actual=${tempFile.length()}",
            )
            return false
        }
        return true
    }

    private fun querySize(
        contentResolver: ContentResolver,
        uri: Uri,
    ): Long? =
        runCatching {
            contentResolver
                .query(uri, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
        }.getOrNull()
}
