package com.jpishimwe.yatta.reader

import android.net.Uri
import com.jpishimwe.yatta.model.ComicWithProgress
import java.security.MessageDigest

/**
 * Identifies a comic to open. The temporary Phase-1 entry point produces these from the SAF picker:
 * [Archive] from `ACTION_OPEN_DOCUMENT` (a single CBZ/PDF document), [Folder] from
 * `ACTION_OPEN_DOCUMENT_TREE` (a folder of images).
 */
sealed interface ComicInput {
    val uri: Uri

    data class Archive(
        override val uri: Uri,
    ) : ComicInput

    data class Folder(
        override val uri: Uri,
    ) : ComicInput
}

/**
 * The `comics.format` value the scanner writes for a folder-of-images comic
 * (`LibraryCandidateFormat.formatOf`) — the one format that maps to [ComicInput.Folder] rather than
 * [ComicInput.Archive]. This is only the reader-input side's own copy of that literal (item 8,
 * series-page review) — the scan/data layer has its own private copies it writes/reads from, and
 * this move doesn't touch those or the DB schema.
 */
const val FORMAT_FOLDER = "FOLDER"

/** Converts a library record to the [ComicInput] the reader engine opens it through. */
fun ComicWithProgress.toComicInput(): ComicInput {
    val uri = Uri.parse(comic.fileUri)
    return if (comic.format == FORMAT_FOLDER) ComicInput.Folder(uri) else ComicInput.Archive(uri)
}

/**
 * Canonical, filesystem-safe comic identity: a SHA-256 hash of the persisted URI. The single key for
 * `(comicId, pageIndex)` disk-cache entries **and** the per-comic resume/settings store, so resume
 * and cache never disagree about what "this comic" is.
 */
fun comicIdFor(uri: Uri): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }.take(32)
}
