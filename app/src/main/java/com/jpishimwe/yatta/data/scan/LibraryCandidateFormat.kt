package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri

private val ARCHIVE_EXTENSIONS = setOf("cbz", "cbr", "cb7", "cbt", "zip", "pdf")

/** A candidate archive or image folder found by [LibraryTreeWalker.walkTree], not yet opened or
 * scanned for metadata. */
data class ComicCandidate(
    val uri: Uri,
    val displayName: String,
    val contentSignature: Long,
    val isFolder: Boolean,
)

internal fun isArchiveFilename(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in ARCHIVE_EXTENSIONS

/**
 * The true `Comic.format` for [candidate]: magic-byte sniff for archives (a `.cbz` is often
 * really a RAR/7z scanlation repack), extension as fallback (also the sole source for TAR,
 * which has no reliable leading magic). Folders always map to `"FOLDER"`.
 */
internal fun resolveComicFormat(
    context: Context,
    candidate: ComicCandidate,
): String {
    if (candidate.isFolder) return formatOf(candidate.displayName, isFolder = true)
    return sniffArchiveFormat(context, candidate.uri)
        ?: formatOf(candidate.displayName, isFolder = false)
}

private fun formatOf(
    name: String,
    isFolder: Boolean,
): String =
    if (isFolder) {
        "FOLDER"
    } else {
        when (name.substringAfterLast('.', "").lowercase()) {
            "pdf" -> "PDF"
            "cbz", "zip" -> "CBZ"
            "cbr" -> "CBR"
            "cb7" -> "CB7"
            "cbt", "tar" -> "CBT"
            else -> "UNKNOWN"
        }
    }
