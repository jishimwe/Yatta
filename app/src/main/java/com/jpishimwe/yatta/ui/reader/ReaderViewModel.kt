package com.jpishimwe.yatta.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Owns the open [ComicSource] and the hoisted [ReaderUiState]. Opens through [ComicSourceFactory]
 * (off the main thread), exposes page count / current page for single-page paged mode, and serves
 * individual pages on demand via [loadPage] (the UI calls it per visible page; the engine's disk
 * cache makes repeats cheap). State flows down through [uiState]; the UI sends [ReaderEvent]s up.
 */
@HiltViewModel
class ReaderViewModel
    @Inject
    constructor(
        private val sourceFactory: ComicSourceFactory,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading)
        val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

        private var source: ComicSource? = null

        fun onEvent(event: ReaderEvent) {
            when (event) {
                is ReaderEvent.Open -> open(event.input)
                is ReaderEvent.PageChanged -> onPageChanged(event.index)
                ReaderEvent.ToggleChrome -> toggleChrome()
            }
        }

        /** Resolve one page through the open source. Off-thread; [PageResult.Failed] if none is open. */
        suspend fun loadPage(index: Int): PageResult =
            source?.openPage(index) ?: PageResult.Failed(index, PageError.MissingEntry)

        private fun open(input: ComicInput) {
            _uiState.value = ReaderUiState.Loading
            viewModelScope.launch {
                closeSource()
                val opened =
                    runCatching { sourceFactory.open(input) }
                        .getOrElse { error ->
                            Log.w(TAG, "Failed to open comic: $input", error)
                            _uiState.value = ReaderUiState.Error(errorMessageFor(error))
                            return@launch
                        }
                source = opened
                _uiState.value =
                    ReaderUiState.Loaded(
                        pageCount = opened.pageCount,
                        currentPage = 0,
                    )
            }
        }

        private fun onPageChanged(index: Int) {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) state.copy(currentPage = index) else state
            }
        }

        private fun toggleChrome() {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) {
                    state.copy(
                        chromeVisible = !state.chromeVisible,
                    )
                } else {
                    state
                }
            }
        }

        private suspend fun closeSource() {
            source?.close()
            source = null
        }

        override fun onCleared() {
            // viewModelScope is already cancelled here, so close on a detached scope to release fds.
            val toClose = source ?: return
            source = null
            CoroutineScope(ioDispatcher).launch(NonCancellable) { toClose.close() }
        }

        private fun errorMessageFor(error: Throwable): Int =
            when (error) {
                is UnsupportedComicFormatException -> R.string.reader_error_unsupported
                else -> R.string.reader_error_open_failed
            }

        private companion object {
            const val TAG = "ReaderViewModel"
        }
    }
