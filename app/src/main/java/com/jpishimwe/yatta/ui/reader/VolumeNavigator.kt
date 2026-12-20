package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.reader.ComicInput
import kotlinx.coroutines.flow.first

/**
 * [ReaderViewModel]'s neighbour/volume-switch collaborator — resolves the previous/next volumes
 * from the series DB record and decides what a boundary over-pull ([AdjacentDirection]) should do.
 * Plain class constructed inside the VM (not `@Inject`ed); [prevInput]/[nextInput]/[nextSavedPage]
 * are VM-private data the UI never sees (same idiom as before the split — see [ReaderViewModel]'s
 * class KDoc). The VM stays the only writer of `_uiState`: [resolveNeighbours] returns the fields
 * to apply rather than writing state itself.
 */
class VolumeNavigator(
    private val libraryRepository: LibraryRepository,
) {
    /** Neighbour inputs resolved from series order. */
    var prevInput: ComicInput? = null
        private set
    var nextInput: ComicInput? = null
        private set

    /** The next volume's saved page, resolved alongside [nextInput] — null when it has no
     * progress row. Drives the `Next` over-pull prompt (#24); [prevInput] has no equivalent
     * because a `Previous` over-pull never prompts. */
    var nextSavedPage: Int? = null
        private set

    /** The [ReaderUiState.Loaded] fields [resolveNeighbours] resolved, for the VM to apply. */
    data class NeighbourResolution(
        val previous: NeighbourComic?,
        val next: NeighbourComic?,
        val seriesVolumeLabel: String,
        val comicId: Long,
    )

    /** What a boundary over-pull ([ReaderViewModel.onEvent]'s `OpenAdjacent`) should do. */
    sealed interface AdjacentResolution {
        data class Open(
            val input: ComicInput,
        ) : AdjacentResolution

        data class Prompt(
            val savedPage: Int,
        ) : AdjacentResolution
    }

    /**
     * Resolves previous/next volumes from the series DB record for the already-fetched [comic].
     * Runs off the main thread (caller's dispatcher); returns the fields to apply to
     * [ReaderUiState.Loaded] after it's published, or null if the series lookup fails. A comic
     * not found in [ordered] is a silent no-op, matching the previous behaviour — neighbours stay
     * whatever they already were.
     */
    suspend fun resolveNeighbours(comic: Comic): NeighbourResolution? {
        val ordered =
            runCatching {
                libraryRepository.getComicsForSeries(comic.seriesId).first()
            }.getOrNull() ?: return null

        val adjacent = selectAdjacentComics(ordered, comic.comicHash)
        val label = ComicDisplayName.label(comic, comic.seriesName)

        val idx = ordered.indexOfFirst { it.comic.comicHash == comic.comicHash }
        if (idx >= 0) {
            prevInput = runCatching { ordered.getOrNull(idx - 1)?.toReaderInput() }.getOrNull()
            val nextComic = ordered.getOrNull(idx + 1)
            nextInput = runCatching { nextComic?.toReaderInput() }.getOrNull()
            nextSavedPage = nextComic?.progress?.page
        }

        return NeighbourResolution(
            previous = adjacent.previous,
            next = adjacent.next,
            seriesVolumeLabel = label,
            comicId = comic.id,
        )
    }

    /**
     * `openAdjacent`'s resolution half: which [ComicInput] to open, or that a `Next` target with
     * saved progress > 0 should prompt instead (#24) rather than open immediately. `Previous`, and
     * a `Next` with no progress, resolve straight to [AdjacentResolution.Open].
     */
    fun resolveAdjacent(direction: AdjacentDirection): AdjacentResolution? {
        val input =
            when (direction) {
                AdjacentDirection.Previous -> prevInput
                AdjacentDirection.Next -> nextInput
            } ?: return null

        val savedPage = nextSavedPage
        if (direction == AdjacentDirection.Next && savedPage != null && savedPage > 0) {
            return AdjacentResolution.Prompt(savedPage)
        }
        return AdjacentResolution.Open(input)
    }

    /** The user's answer to a pending volume-switch prompt — the pending next volume's input, or
     * null if it's gone stale (e.g. the comic was closed before answering). */
    fun resolveVolumeSwitch(): ComicInput? = nextInput

    /** Clears all neighbour state — called on comic close so a stale [prevInput]/[nextInput] can
     * never be opened against the wrong comic. */
    fun clear() {
        prevInput = null
        nextInput = null
        nextSavedPage = null
    }
}
