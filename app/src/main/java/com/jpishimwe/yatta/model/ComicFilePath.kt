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

    /** The escalation ladder for colliding root labels (see [rootLabels]) tops out here. */
    private const val COLLISION_MAX_SEGMENTS = 4

    private const val DOCUMENT = "/document/"
    private const val TREE = "/tree/"

    /**
     * A disambiguated root label: [path] is the folder label ([rootLabel]'s last-segments join),
     * [volume] is the raw SAF volume token (`"primary"`, `"1A2B-3C4D"`, ...) — non-null only when it
     * was needed to tell two roots apart. The UI, not this pure model, turns a volume token into a
     * display string.
     */
    data class RootLabel(
        val path: String,
        val volume: String?,
    )

    /** A root URI's folders plus the raw volume token ahead of the `:`, or null if absent. */
    private data class ParsedRoot(
        val folders: List<String>,
        val volume: String?,
    )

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
     *
     * Doesn't know about other roots, so it can't disambiguate two roots that land on the same
     * label — see [rootLabels] for that.
     */
    fun rootLabel(rootUri: String): String? =
        parseRoot(rootUri)?.let { labelFor(it.folders, MAX_SEGMENTS) }

    /**
     * [rootLabel] for a whole library list at once, disambiguating any roots that land on the same
     * label — issue #19: two roots both named `Books` on different volumes rendered identically,
     * and a single-URI function has no way to know that, since collision is a property of the set,
     * not of one URI.
     *
     * One entry per input, in input order; null where the URI is unparseable (same cases
     * [rootLabel] returns null for). Every entry starts at [rootLabel]'s own last-two-segments
     * label, so a set with no collisions returns exactly what [rootLabel] would for each — that
     * matters, it keeps non-colliding sets (the overwhelming majority) off the escalation ladder
     * entirely and so off screenshot goldens. Only entries that collide climb the ladder: try 3
     * trailing segments, then 4; a group still colliding at 4 gets [RootLabel.volume] set instead.
     * Groups are resolved independently, so disambiguating one collision never touches an unrelated
     * root's label.
     */
    fun rootLabels(rootUris: List<String>): List<RootLabel?> {
        val parsed = rootUris.map { parseRoot(it) }
        val labels =
            MutableList(parsed.size) { i -> parsed[i]?.let { labelFor(it.folders, MAX_SEGMENTS) } }
        val volumes = MutableList<String?>(parsed.size) { null }

        val parseableIndices = parsed.indices.filter { parsed[it] != null }
        resolveCollisions(parseableIndices, MAX_SEGMENTS, parsed, labels, volumes)

        return parsed.indices.map { i ->
            parsed[i]?.let {
                RootLabel(path = labels[i]!!, volume = volumes[i])
            }
        }
    }

    /**
     * Escalates a colliding group's label from [level] trailing segments up towards
     * [COLLISION_MAX_SEGMENTS], regrouping after each step since escalating can split a group into
     * a resolved subgroup and a still-colliding one. A subgroup still colliding once [level] hits
     * the max gets [RootLabel.volume] set on every member instead of a longer path.
     */
    private fun resolveCollisions(
        indices: List<Int>,
        level: Int,
        parsed: List<ParsedRoot?>,
        labels: MutableList<String?>,
        volumes: MutableList<String?>,
    ) {
        for (group in indices.groupBy { labels[it] }.values) {
            if (group.size <= 1) continue
            if (level >= COLLISION_MAX_SEGMENTS) {
                for (i in group) volumes[i] = parsed[i]?.volume
                continue
            }
            val nextLevel = level + 1
            for (i in group) labels[i] = labelFor(parsed[i]!!.folders, nextLevel)
            resolveCollisions(group, nextLevel, parsed, labels, volumes)
        }
    }

    private fun labelFor(
        folders: List<String>,
        segments: Int,
    ): String = folders.takeLast(segments).joinToString(" / ")

    /**
     * Shared by [rootLabel] and [rootLabels]: a root URI's folders plus its raw volume token, or
     * null for the same unparseable cases [rootLabel] has always returned null for.
     */
    private fun parseRoot(rootUri: String): ParsedRoot? {
        val encoded = documentPart(rootUri) ?: return null
        val decoded = percentDecode(encoded)
        val colonIndex = decoded.indexOf(':')
        val volume = if (colonIndex >= 0) decoded.substring(0, colonIndex) else null
        val path = decoded.substringAfter(':', decoded)
        val folders = path.split('/').filter { it.isNotBlank() }
        if (folders.isEmpty()) return null
        return ParsedRoot(folders, volume)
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
