package com.jpishimwe.yatta.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.ComicSettings
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import com.jpishimwe.yatta.reader.comicIdFor
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.Prefetcher
import com.jpishimwe.yatta.reader.decode.SpreadCompositor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
 * Per-comic settings (mode, direction, fit, last page) are persisted via [ComicSettingsStore] and
 * restored on open. The [Prefetcher] warms the disk cache ±2 pages around the current page.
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
        private val settingsStore: ComicSettingsStore,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading)
        val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

        private var source: ComicSource? = null
        private var currentComicId: String? = null

        /**
         * Per-page spread layout — wide pages (already-double spreads) stand alone. Held separately
         * from [uiState] so the header scan can publish it without perturbing the page-event stream.
         * `null` until the scan completes; the spread pager falls back to a provisional all-pairs
         * layout in the meantime.
         */
        private val _spreadLayout = MutableStateFlow<List<SpreadSlot>?>(null)
        val spreadLayout: StateFlow<List<SpreadSlot>?> = _spreadLayout.asStateFlow()
        private var layoutJob: Job? = null

        private val prefetcher = Prefetcher(scope = viewModelScope, ioDispatcher = ioDispatcher)

        fun onEvent(event: ReaderEvent) {
            when (event) {
                is ReaderEvent.Open -> open(event.input)
                is ReaderEvent.PageChanged -> onPageChanged(event.index)
                ReaderEvent.ToggleChrome -> toggleChrome()
                is ReaderEvent.SetReadingMode -> setReadingMode(event.mode)
                is ReaderEvent.SetDirection -> setDirection(event.direction)
                is ReaderEvent.SetFitMode -> setFitMode(event.mode)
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

            if (leftIndex < 0 && rightIndex >= 0) return loadPage(rightIndex)
            if (rightIndex < 0 && leftIndex >= 0) return loadPage(leftIndex)
            if (leftIndex < 0) return PageResult.Failed(0, PageError.MissingEntry)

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
                val comicId = comicIdFor(input.uri)
                currentComicId = comicId

                val saved = settingsStore.load(comicId)

                _uiState.value =
                    ReaderUiState.Loaded(
                        pageCount = opened.pageCount,
                        currentPage = saved?.page ?: 0,
                        readingMode = saved?.readingMode ?: ReadingMode.Single,
                        direction = saved?.direction ?: ReadingDirection.Ltr,
                        fitMode = saved?.fitMode ?: FitMode.Screen,
                    )

                if (saved == null) inferAndApplyReadingMode(opened)
                val currentPage = (_uiState.value as? ReaderUiState.Loaded)?.currentPage ?: 0
                prefetcher.warmAround(opened, currentPage, opened.pageCount)
                computeSpreadLayout(opened)
            }
        }

        /**
         * Scans every page's header dimensions (cheap — no decode) to build the spread layout, so a
         * page that is already a two-page spread occupies its own slot instead of being paired. Runs
         * off the main thread and publishes to [spreadLayout]; a failure to size a page leaves it as
         * a normal portrait page.
         */
        private fun computeSpreadLayout(src: ComicSource) {
            layoutJob =
                viewModelScope.launch(ioDispatcher) {
                    val wide =
                        (0 until src.pageCount).map { i ->
                            runCatching { src.pageDimensions(i) }.getOrNull()?.isWideSpread()
                        }
                    _spreadLayout.value = buildSpreadLayout(wide)
                }
        }

        /**
         * Peeks at the first few pages' intrinsic sizes to infer webtoon mode. Only run when there
         * are no saved settings (i.e. first open). Very tall pages suggest a vertical-strip webtoon.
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
            val current = _uiState.value as? ReaderUiState.Loaded ?: return
            source?.let { prefetcher.warmAround(it, index, current.pageCount) }
            persistSettings()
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
            persistSettings()
        }

        private fun setDirection(direction: ReadingDirection) {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) state.copy(direction = direction) else state
            }
            persistSettings()
        }

        private fun setFitMode(mode: FitMode) {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) state.copy(fitMode = mode) else state
            }
            persistSettings()
        }

        private fun persistSettings() {
            val state = _uiState.value as? ReaderUiState.Loaded ?: return
            val comicId = currentComicId ?: return
            viewModelScope.launch {
                settingsStore.save(
                    comicId,
                    ComicSettings(
                        page = state.currentPage,
                        readingMode = state.readingMode,
                        direction = state.direction,
                        fitMode = state.fitMode,
                        completed = state.currentPage >= state.pageCount - 1,
                    ),
                )
            }
        }

        private suspend fun closeSource() {
            prefetcher.cancel()
            layoutJob?.cancel()
            layoutJob = null
            _spreadLayout.value = null
            source?.close()
            source = null
            currentComicId = null
        }

        override fun onCleared() {
            val toClose = source
            val finalState = _uiState.value as? ReaderUiState.Loaded
            val finalComicId = currentComicId
            source = null
            CoroutineScope(ioDispatcher).launch(NonCancellable) {
                if (finalState != null && finalComicId != null) {
                    runCatching {
                        settingsStore.save(
                            finalComicId,
                            ComicSettings(
                                page = finalState.currentPage,
                                readingMode = finalState.readingMode,
                                direction = finalState.direction,
                                fitMode = finalState.fitMode,
                                completed = finalState.currentPage >= finalState.pageCount - 1,
                            ),
                        )
                    }
                }
                toClose?.close()
            }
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
