package com.jpishimwe.yatta.ui.reader

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.scan.CoverThumbnailExtractor
import com.jpishimwe.yatta.data.scan.VolumeAvailability
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.decode.SpreadCompositor
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

/**
 * Owns the open [ComicSource] and the hoisted [ReaderUiState]. Opens through [ComicSourceFactory]
 * (off the main thread), exposes page count / current page, and serves individual pages on demand
 * via [loadPage] / [loadSpread]. Per-comic settings are persisted via [ComicSettingsStore].
 *
 * [LibraryRepository] is queried once per open to resolve series neighbours for the boundary
 * over-pull and the [Loaded.previous] / [Loaded.next] UI descriptors, and — sharing that same
 * `getComicByUri` lookup — the series' `reading_direction` for [resolveReadingDirection]'s rung 2.
 * Neighbour [ComicInput]s are kept VM-private; the UI only ever sees [NeighbourComic] descriptors.
 */
@HiltViewModel
class ReaderViewModel
    @Inject
    constructor(
        sourceFactory: ComicSourceFactory,
        cache: PageExtractionCache,
        thumbnailStore: PageThumbnailStore,
        spreadCompositor: SpreadCompositor,
        settingsStore: ComicSettingsStore,
        appSettingsStore: AppSettingsStore,
        filterSettingsStore: FilterSettingsStore,
        libraryRepository: LibraryRepository,
        coverExtractor: CoverThumbnailExtractor,
        volumeAvailability: VolumeAvailability,
        val paletteCache: CoverPaletteCache,
        /** Read directly by [ReaderScreen] to seed [LocalSharpenShader] — same "VM-owned singleton,
         * threaded to the UI as a plain value" idiom as [paletteCache]. */
        val sharpenShader: SharpenShader,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<ReaderUiState>(ReaderUiState.Loading())
        val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

        private var source: ComicSource? = null
        private var currentComicId: String? = null
        private var currentComicDbId: Long? = null
        private var currentSeriesId: Long? = null
        private var directionOrigin: DirectionOrigin = DirectionOrigin.AppDefault

        private val volumeNavigator = VolumeNavigator(libraryRepository)
        private val settingsPersister =
            ReaderSettingsPersister(
                settingsStore,
                appSettingsStore,
                filterSettingsStore,
                viewModelScope,
                currentComicId = { currentComicId },
            )
        private val pageLoader =
            ReaderPageLoader(
                cache,
                thumbnailStore,
                spreadCompositor,
                coverExtractor,
                libraryRepository,
                viewModelScope,
                ioDispatcher,
            )
        private val comicOpener =
            ReaderComicOpener(
                sourceFactory,
                settingsStore,
                appSettingsStore,
                filterSettingsStore,
                libraryRepository,
                volumeAvailability,
                ioDispatcher,
            )

        private val _spreadLayout = MutableStateFlow<List<SpreadSlot>?>(null)
        val spreadLayout: StateFlow<List<SpreadSlot>?> = _spreadLayout.asStateFlow()
        private var layoutJob: Job? = null

        fun onEvent(event: ReaderEvent) {
            when (event) {
                is ReaderEvent.Open -> open(event.input, startPage = event.startPage)
                is ReaderEvent.PageChanged -> onPageChanged(event.index)
                ReaderEvent.ToggleChrome ->
                    updateLoaded { it.copy(chromeVisible = !it.chromeVisible) }
                is ReaderEvent.SetReadingMode -> {
                    // auto = window-width default switch; neither pins nor persists the mode.
                    updateLoaded {
                        it.copy(
                            readingMode = event.mode,
                            readingModeUserPinned = it.readingModeUserPinned || !event.auto,
                        )
                    }
                    if (!event.auto) persistSettings()
                }
                is ReaderEvent.SetDirection -> {
                    // Explicit chrome pick — pins direction (D1) so it survives close/reopen.
                    directionOrigin = DirectionOrigin.Pinned
                    updateLoaded { it.copy(direction = event.direction) }
                    persistSettings()
                }
                // #32/N7: writes current direction to rung 4 without touching this comic's own pin.
                ReaderEvent.PromoteDirectionToDefault ->
                    loadedState()?.let {
                        settingsPersister.promoteDirectionToDefault(it.direction)
                    }
                is ReaderEvent.SetFitMode -> {
                    updateLoaded { it.copy(fitMode = event.mode) }
                    persistSettings()
                }
                is ReaderEvent.OpenAdjacent ->
                    when (val res = volumeNavigator.resolveAdjacent(event.direction)) {
                        null -> Unit
                        is VolumeNavigator.AdjacentResolution.Open ->
                            open(res.input, isReopening = true)
                        is VolumeNavigator.AdjacentResolution.Prompt ->
                            loadedState()?.next?.title?.let { title ->
                                val prompt = PendingVolumeSwitch(title, res.savedPage)
                                updateLoaded { it.copy(pendingVolumeSwitch = prompt) }
                            }
                    }
                is ReaderEvent.ResolveVolumeSwitch ->
                    volumeNavigator.resolveVolumeSwitch()?.let { input ->
                        val start = if (event.startFromBeginning) 0 else null
                        open(input, isReopening = true, startPage = start)
                    }
                ReaderEvent.CancelVolumeSwitch ->
                    updateLoaded { it.copy(pendingVolumeSwitch = null) }
                is ReaderEvent.SetCoverFromPage ->
                    pageLoader.setCoverFromPage(
                        source,
                        currentComicId,
                        currentComicDbId,
                        currentSeriesId,
                        event.pageIndex,
                    )
                is ReaderEvent.SetFilter -> setFilter(event.spec)
                ReaderEvent.ResetFilter -> setFilter(PageFilterSpec.None)
                ReaderEvent.SaveFilterAsDefault ->
                    loadedState()?.let { settingsPersister.saveFilterAsDefault(it.filterSpec) }
            }
        }

        /** Resolve one page through the open source; returns [PageResult.Failed] if no source. */
        suspend fun loadPage(index: Int): PageResult = pageLoader.loadPage(source, index)

        suspend fun cropBounds(index: Int): CropBounds =
            pageLoader.cropBounds(source, currentComicId, loadedState()?.filterSpec, index)

        suspend fun pageFileForShare(index: Int): File? =
            pageLoader.pageFileForShare(source, currentComicId, index)

        suspend fun thumbnailFile(index: Int): File? =
            pageLoader.thumbnailFile(source, currentComicId, index)

        suspend fun loadSpread(
            leftIndex: Int,
            rightIndex: Int,
        ): PageResult = pageLoader.loadSpread(source, currentComicId, leftIndex, rightIndex)

        private fun open(
            input: ComicInput,
            isReopening: Boolean = false,
            startPage: Int? = null,
        ) {
            _uiState.value = ReaderUiState.Loading(isReopening = isReopening)
            // Drop any filter edit still debouncing for the comic being left.
            settingsPersister.resetPendingFilterSave()
            pageLoader.clearCropCache()
            viewModelScope.launch {
                closeSource()
                val opened =
                    when (val res = comicOpener.openSession(input, startPage)) {
                        is ReaderComicOpener.OpenSessionResult.Failed -> {
                            _uiState.value = ReaderUiState.Error(res.messageRes)
                            return@launch
                        }
                        is ReaderComicOpener.OpenSessionResult.Opened -> res
                    }
                source = opened.source
                currentComicId = opened.comicId
                currentComicDbId = opened.comic?.id
                currentSeriesId = opened.comic?.seriesId
                directionOrigin = opened.directionOrigin
                _uiState.value = opened.initialState
                launchPostOpenWork(opened)
            }
        }

        private fun launchPostOpenWork(opened: ReaderComicOpener.OpenSessionResult.Opened) {
            if (!opened.hadSavedSettings) {
                viewModelScope.launch {
                    if (comicOpener.shouldInferWebtoon(opened.source)) {
                        updateLoaded { it.copy(readingMode = ReadingMode.WebtoonVertical) }
                    }
                }
            }
            val currentPage = loadedState()?.currentPage ?: 0
            pageLoader.warmAround(opened.source, currentPage, opened.source.pageCount)
            layoutJob =
                viewModelScope.launch(ioDispatcher) {
                    _spreadLayout.value = comicOpener.computeWidePages(opened.source)
                }
            opened.comic?.let { comic ->
                viewModelScope.launch(ioDispatcher) {
                    val res = volumeNavigator.resolveNeighbours(comic) ?: return@launch
                    // Guard the D5 in-place reopen race with opened.comicId.
                    updateLoaded(opened.comicId) { it.withNeighbours(res) }
                }
            }
            viewModelScope.launch(ioDispatcher) {
                val res =
                    comicOpener.resolveMetadataSummary(
                        src = opened.source,
                        comicId = opened.comicId,
                        currentState = { _uiState.value },
                        currentOrigin = { directionOrigin },
                    ) ?: return@launch
                if (res.applyDirection) directionOrigin = DirectionOrigin.ComicInfo
                updateLoaded(opened.comicId, res.updatedState)
            }
        }

        private fun onPageChanged(index: Int) {
            val next = loadedState()?.withPageTurn(index) ?: return
            updateLoaded { it.withPageTurn(index) ?: it }
            source?.let { pageLoader.warmAround(it, index, next.pageCount) }
            persistSettings()
        }

        private fun setFilter(spec: PageFilterSpec) {
            if (loadedState() == null) return
            updateLoaded { it.copy(filterSpec = spec) }
            settingsPersister.queueFilterSave(spec)
        }

        private fun persistSettings() {
            val state = loadedState() ?: return
            val comicId = currentComicId ?: return
            val pinned = directionOrigin == DirectionOrigin.Pinned
            settingsPersister.persistSettings(comicId, state, pinned)
        }

        private fun loadedState(): ReaderUiState.Loaded? = _uiState.value as? ReaderUiState.Loaded

        private inline fun updateLoaded(
            comicKey: String? = null,
            crossinline transform: (ReaderUiState.Loaded) -> ReaderUiState.Loaded,
        ) = _uiState.update { it.mapLoaded(comicKey, transform) }

        private suspend fun closeSource() {
            pageLoader.cancelPrefetch()
            layoutJob?.cancel()
            layoutJob = null
            _spreadLayout.value = null
            volumeNavigator.clear()
            currentComicDbId = null
            currentSeriesId = null
            source?.close()
            source = null
            currentComicId = null
        }

        override fun onCleared() {
            val toClose = source
            val finalState = loadedState()
            val finalComicId = currentComicId
            val finalDirectionPinned = directionOrigin == DirectionOrigin.Pinned
            source = null
            comicOpener.flushAndClose(toClose, finalComicId, finalState, finalDirectionPinned)
        }
    }
