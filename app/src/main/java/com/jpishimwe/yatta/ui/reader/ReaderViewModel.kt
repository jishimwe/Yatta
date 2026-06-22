package com.jpishimwe.yatta.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import com.jpishimwe.yatta.reader.comicIdFor
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SpreadCompositor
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
 * (off the main thread), exposes page count / current page, and serves individual pages on demand
 * via [loadPage] (the UI calls it per visible page; the engine's disk cache makes repeats cheap).
 * Two-page spreads are served by [loadSpread], which stitches adjacent cache files via [SpreadCompositor].
 *
 * State flows down through [uiState]; the UI sends [ReaderEvent]s up via [onEvent].
 */
@HiltViewModel
class ReaderViewModel
    @Inject
    constructor(
        private val sourceFactory: ComicSourceFactory,
        private val cache: PageExtractionCache,
        private val spreadCompositor: SpreadCompositor,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading)
        val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

        private var source: ComicSource? = null
        private var currentComicId: String? = null

        fun onEvent(event: ReaderEvent) {
            when (event) {
                is ReaderEvent.Open -> open(event.input)
                is ReaderEvent.PageChanged -> onPageChanged(event.index)
                ReaderEvent.ToggleChrome -> toggleChrome()
                is ReaderEvent.SetReadingMode -> setReadingMode(event.mode)
                is ReaderEvent.SetDirection -> setDirection(event.direction)
            }
        }

        /** Resolve one page through the open source. Off-thread; returns [PageResult.Failed] if no source is open. */
        suspend fun loadPage(index: Int): PageResult =
            source?.openPage(index) ?: PageResult.Failed(index, PageError.MissingEntry)

        /**
         * Resolve a two-page spread. Ensures both pages are in the disk cache, then delegates to
         * [SpreadCompositor] to stitch them into a single telephoto source. A -1 index means blank
         * (cover-alone or odd-count last page); if only one side is valid, [loadPage] is used instead.
         */
        suspend fun loadSpread(
            leftIndex: Int,
            rightIndex: Int,
        ): PageResult {
            val cId = currentComicId ?: return PageResult.Failed(0, PageError.MissingEntry)
            val src = source ?: return PageResult.Failed(0, PageError.MissingEntry)

            // Single-page fallbacks (cover alone or odd-count final page).
            if (leftIndex < 0 && rightIndex >= 0) return loadPage(rightIndex)
            if (rightIndex < 0 && leftIndex >= 0) return loadPage(leftIndex)
            if (leftIndex < 0) return PageResult.Failed(0, PageError.MissingEntry)

            // Pre-populate both cache entries; propagate page-level failures.
            val leftResult = src.openPage(leftIndex)
            if (leftResult is PageResult.Failed) return leftResult
            val rightResult = src.openPage(rightIndex)
            if (rightResult is PageResult.Failed) return rightResult

            val leftFile = cache.fileFor(cId, leftIndex).takeIf { it.exists() }
            val rightFile = cache.fileFor(cId, rightIndex).takeIf { it.exists() }

            return spreadCompositor.stitch(cId, leftIndex, rightIndex, leftFile, rightFile)
        }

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
                currentComicId = comicIdFor(input.uri)

                _uiState.value =
                    ReaderUiState.Loaded(
                        pageCount = opened.pageCount,
                        currentPage = 0,
                    )

                inferAndApplyReadingMode(opened)
            }
        }

        /**
         * Peeks at the first few pages' intrinsic sizes to infer webtoon mode. Very tall pages
         * (height > [WEBTOON_RATIO] × width) suggest a vertical-strip webtoon. Skipped if no
         * intrinsic sizes are available (e.g. PDF sources don't set them cheaply).
         */
        private fun inferAndApplyReadingMode(src: ComicSource) {
            viewModelScope.launch {
                val pagesToCheck = minOf(WEBTOON_CHECK_PAGES, src.pageCount)
                var tallCount = 0
                var checkedCount = 0
                for (i in 0 until pagesToCheck) {
                    val result = src.openPage(i)
                    if (result is PageResult.Image) {
                        val size = result.page.intrinsicSize ?: continue
                        checkedCount++
                        if (size.height > size.width * WEBTOON_RATIO) tallCount++
                    }
                }
                if (checkedCount > 0 && tallCount > checkedCount / 2) {
                    _uiState.update { state ->
                        if (state is ReaderUiState.Loaded) {
                            state.copy(readingMode = ReadingMode.WebtoonVertical)
                        } else {
                            state
                        }
                    }
                }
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
                    state.copy(chromeVisible = !state.chromeVisible)
                } else {
                    state
                }
            }
        }

        private fun setReadingMode(mode: ReadingMode) {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) state.copy(readingMode = mode) else state
            }
        }

        private fun setDirection(direction: com.jpishimwe.yatta.model.ReadingDirection) {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) state.copy(direction = direction) else state
            }
        }

        private suspend fun closeSource() {
            source?.close()
            source = null
            currentComicId = null
        }

        override fun onCleared() {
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
            const val WEBTOON_CHECK_PAGES = 3
            const val WEBTOON_RATIO = 2.5f
        }
    }
