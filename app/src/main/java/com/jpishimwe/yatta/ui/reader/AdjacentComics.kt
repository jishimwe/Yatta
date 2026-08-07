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
 * Reads a raw scroll delta on the reading axis as a reading-order direction — null for a zero
 * delta, which is neither. [isRtl] flips the mapping: in a right-to-left (or webtoon-reversed)
 * pager, a pull *towards* the next volume is a **positive** delta, not a negative one.
 *
 * Pure, and deliberately the single source of this mapping: [BoundaryOverpull] needs it twice per
 * event — once to decide "is this a pull at a boundary", once to decide "is the finger dragging
 * back out of the peek" — and those two answers disagreeing is exactly the defect this replaces.
 * The drag-back test used to compare the raw sign (`dir == Next && axisDelta > 0`), which is only
 * correct for LTR; under RTL every event after the first cancelled the peek it had just started,
 * so the pull oscillated near zero and could never cross the open threshold.
 */
fun overpullDirection(
    axisDelta: Float,
    isRtl: Boolean,
): AdjacentDirection? =
    when {
        axisDelta == 0f -> null
        (axisDelta < 0) != isRtl -> AdjacentDirection.Next
        else -> AdjacentDirection.Previous
    }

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
