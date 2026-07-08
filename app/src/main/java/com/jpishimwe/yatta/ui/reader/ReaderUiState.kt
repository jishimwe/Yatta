package com.jpishimwe.yatta.ui.reader

import androidx.annotation.StringRes
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Hoisted reader state. Emitted by [ReaderViewModel] as a `StateFlow`; the UI is a pure function
 * of it. [Error] is reserved for open-level failures — a single broken page rides on
 * [com.jpishimwe.yatta.reader.PageResult.Failed] and renders an error tile without leaving [Loaded].
 */
sealed interface ReaderUiState {
    /**
     * [isReopening] suppresses the library-cover entry overlay when an adjacent comic is opened
     * in-place (the overlay would show the wrong cover under a stale shared-element key).
     */
    data class Loading(
        val isReopening: Boolean = false,
    ) : ReaderUiState

    data class Loaded(
        val pageCount: Int,
        val currentPage: Int,
        val readingMode: ReadingMode = ReadingMode.Single,
        val direction: ReadingDirection = ReadingDirection.Ltr,
        val fitMode: FitMode = FitMode.Screen,
        val chromeVisible: Boolean = true,
        /** UI descriptor for the previous volume in series order; null at a series boundary. */
        val previous: NeighbourComic? = null,
        /** UI descriptor for the next volume in series order; null at a series boundary. */
        val next: NeighbourComic? = null,
        /**
         * Stable identity key for the open comic (derived from URI). Used to re-key thumbnail
         * [androidx.compose.runtime.produceState] calls on in-place adjacent-volume reopens so
         * stale thumbnails from the previous comic never linger in the grid.
         */
        val comicKey: String = "",
        /**
         * "<Series> — Vol. XX" (via [com.jpishimwe.yatta.model.ComicDisplayName.label]), shown in
         * chrome in place of the raw page count. Null until resolved, or if the comic has no
         * library record — chrome falls back to the numeric page count in that case.
         */
        val seriesVolumeLabel: String? = null,
    ) : ReaderUiState

    data class Error(
        @param:StringRes val messageRes: Int,
    ) : ReaderUiState
}

/** Everything the UI can ask the reader to do. State flows down; these events flow up. */
sealed interface ReaderEvent {
    data class Open(
        val input: ComicInput,
        val startPage: Int? = null,
    ) : ReaderEvent

    data class PageChanged(
        val index: Int,
    ) : ReaderEvent

    data object ToggleChrome : ReaderEvent

    data class SetReadingMode(
        val mode: ReadingMode,
    ) : ReaderEvent

    data class SetDirection(
        val direction: ReadingDirection,
    ) : ReaderEvent

    data class SetFitMode(
        val mode: FitMode,
    ) : ReaderEvent

    /** Over-pull boundary gesture: close the current source and open the adjacent volume in-place. */
    data class OpenAdjacent(
        val direction: AdjacentDirection,
    ) : ReaderEvent

    /** Long-press page action: regenerate this comic's cover thumbnail from the given page. */
    data class SetCoverFromPage(
        val pageIndex: Int,
    ) : ReaderEvent
}
