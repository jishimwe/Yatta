package com.jpishimwe.yatta.ui.reader

import android.net.Uri
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Lightweight UI descriptor for a neighbouring volume. Shown in the over-pull peek panel;
 * the [ComicInput] for navigation stays VM-private.
 */
data class NeighbourComic(
    val title: String,
    val coverThumbPath: String?,
)

/** Direction for a boundary over-pull open. */
enum class AdjacentDirection { Previous, Next }

/**
 * Resolved adjacent volumes in series order. Either neighbour is null when the current comic
 * is at a series boundary, the series has one item, or [currentHash] was not found.
 */
data class AdjacentComics(
    val previous: NeighbourComic?,
    val next: NeighbourComic?,
)

/**
 * Pure function: from [ordered] comics (ascending issue/title) and [currentHash], returns
 * lightweight UI descriptors for the previous and next volumes. Safe for all edge cases.
 */
fun selectAdjacentComics(
    ordered: List<ComicWithProgress>,
    currentHash: String,
): AdjacentComics {
    if (ordered.isEmpty()) return AdjacentComics(null, null)
    val idx = ordered.indexOfFirst { it.comic.comicHash == currentHash }
    if (idx < 0) return AdjacentComics(null, null)
    return AdjacentComics(
        previous = ordered.getOrNull(idx - 1)?.toNeighbour(),
        next = ordered.getOrNull(idx + 1)?.toNeighbour(),
    )
}

/** Converts a library record to a [ComicInput] for the reader VM. */
internal fun ComicWithProgress.toReaderInput(): ComicInput {
    val uri = Uri.parse(comic.fileUri)
    return if (comic.format == "FOLDER") ComicInput.Folder(uri) else ComicInput.Archive(uri)
}

private fun ComicWithProgress.toNeighbour(): NeighbourComic =
    NeighbourComic(
        title = comic.title ?: comic.seriesName ?: comic.fileUri.substringAfterLast('/'),
        coverThumbPath = comic.coverThumbPath,
    )
