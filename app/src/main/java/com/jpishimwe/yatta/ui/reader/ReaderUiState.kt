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
    /** A comic open is in progress (reading the central directory / enumerating the folder). */
    data object Loading : ReaderUiState

    /**
     * A comic is open and pageable. 1a-ii ships single-page paged mode, LTR, fit-screen; the mode/
     * direction/fit fields carry the eventual settings so later sub-milestones extend without a
     * state reshape.
     */
    data class Loaded(
        val pageCount: Int,
        val currentPage: Int,
        val readingMode: ReadingMode = ReadingMode.Single,
        val direction: ReadingDirection = ReadingDirection.Ltr,
        val fitMode: FitMode = FitMode.Screen,
        val chromeVisible: Boolean = true,
    ) : ReaderUiState

    /** The source could not be opened at all. [messageRes] is a user-facing reason. */
    data class Error(
        @param:StringRes val messageRes: Int,
    ) : ReaderUiState
}

/** Everything the UI can ask the reader to do. State flows down; these events flow up. */
sealed interface ReaderEvent {
    /** Open (or replace) the comic the temporary picker handed us. */
    data class Open(
        val input: ComicInput,
    ) : ReaderEvent

    /** The pager settled on a new page. */
    data class PageChanged(
        val index: Int,
    ) : ReaderEvent

    /** A tap on the page toggled the chrome (top bar + page slider). */
    data object ToggleChrome : ReaderEvent
}
