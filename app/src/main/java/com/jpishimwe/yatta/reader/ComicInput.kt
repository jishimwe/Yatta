package com.jpishimwe.yatta.reader

import android.net.Uri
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
 * Canonical, filesystem-safe comic identity: a SHA-256 hash of the persisted URI. The single key for
 * `(comicId, pageIndex)` disk-cache entries **and** the per-comic resume/settings store, so resume
 * and cache never disagree about what "this comic" is.
 */
fun comicIdFor(uri: Uri): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())
    return bytes.joinToString("") { "%02x".format(it) }.take(32)
}
