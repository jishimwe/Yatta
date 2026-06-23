package com.jpishimwe.yatta.ui.reader

import androidx.annotation.StringRes
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Hoisted reader state. Emitted by [ReaderViewModel] as a `StateFlow`; the UI is a pure function of
 * it. [Error] is reserved for **open-level** failures (the whole comic can't be opened) — a single
 * broken page rides on [com.jpishimwe.yatta.reader.PageResult.Failed] and renders an error tile
 * without leaving [Loaded].
 */
sealed interface ReaderUiState {
    data object Loading : ReaderUiState

    data class Loaded(
        val pageCount: Int,
        val currentPage: Int,
        val readingMode: ReadingMode = ReadingMode.Single,
        val direction: ReadingDirection = ReadingDirection.Ltr,
        val fitMode: FitMode = FitMode.Screen,
        val chromeVisible: Boolean = true,
    ) : ReaderUiState

    data class Error(
        @param:StringRes val messageRes: Int,
    ) : ReaderUiState
}

/** Everything the UI can ask the reader to do. State flows down; these events flow up. */
sealed interface ReaderEvent {
    data class Open(
        val input: ComicInput,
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
}
