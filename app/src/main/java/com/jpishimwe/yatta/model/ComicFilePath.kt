package com.jpishimwe.yatta.model

import java.net.URLDecoder

/**
 * Turns a SAF document URI into the folder path a person can actually read.
 *
 * The actions sheet used to print [Comic.fileUri] raw and ellipsize it to one line, which produced
 * `content://com.android.externalstorage.documents/tree/primary%3ABooks/document/primary%3AB…` —
 * every character of it either scheme boilerplate or percent-encoding, and the part that identifies
 * the file cut off. Nobody can read that.
 *
 * What is actually worth saying is *where the comic lives*, so this drops the scheme, the authority,
 * the storage-volume qualifier, and the filename — the title already names the file — leaving the
 * last [MAX_SEGMENTS] folders: `Books / Claymore [Digital] [VIZ Media]`.
 *
 * Pure and platform-agnostic (no `android.net.Uri`) so it unit-tests without Robolectric.
 */
object ComicFilePath {
    /** Enough to place the comic without wrapping the sheet header onto three lines. */
    private const val MAX_SEGMENTS = 2

    private const val DOCUMENT = "/document/"
    private const val TREE = "/tree/"

    /**
     * The comic's containing folders, or null when there is nothing useful to say — an unparseable
     * URI, or a file sitting at the volume root.
     */
    fun folderLabel(fileUri: String): String? {
        val encoded = documentPart(fileUri) ?: return null
        // "primary:Books/Claymore/Vol 1.cbz" -> drop the volume qualifier ahead of the colon.
        val decoded = percentDecode(encoded)
        val path = decoded.substringAfter(':', decoded)
        val folders =
            path
                .split('/')
                .filter { it.isNotBlank() }
                .dropLast(1)
        if (folders.isEmpty()) return null
        return folders.takeLast(MAX_SEGMENTS).joinToString(" / ")
    }

    /**
     * A library root's own tree URI, as the folder path a person can read (Manage Libraries sheet,
     * task 21) — like [folderLabel] but without dropping a last segment: a root has no filename to
     * exclude, so [folderLabel]'s `dropLast(1)` would wrongly drop the root's own last real folder.
     */
    fun rootLabel(rootUri: String): String? {
        val encoded = documentPart(rootUri) ?: return null
        val decoded = percentDecode(encoded)
        val path = decoded.substringAfter(':', decoded)
        val folders = path.split('/').filter { it.isNotBlank() }
        if (folders.isEmpty()) return null
        return folders.takeLast(MAX_SEGMENTS).joinToString(" / ")
    }

    /**
     * A tree URI repeats the volume before `/document/`, so match on the **last** occurrence: the
     * document half is the one naming this comic. Folder-backed comics have no document part, and
     * fall back to the tree.
     */
    private fun documentPart(fileUri: String): String? =
        when {
            fileUri.contains(DOCUMENT) -> fileUri.substringAfterLast(DOCUMENT)
            fileUri.contains(TREE) -> fileUri.substringAfterLast(TREE)
            else -> null
        }?.takeIf { it.isNotBlank() }

    /**
     * Percent-decoding only. [URLDecoder] also maps `+` to a space — an HTML-form rule that does not
     * hold in a URI path, where `+` is a literal character. Pre-escaping it keeps a folder like
     * "Berserk + Extras" from decoding to "Berserk   Extras".
     */
    private fun percentDecode(value: String): String =
        URLDecoder.decode(value.replace("+", "%2B"), Charsets.UTF_8.name())
}
