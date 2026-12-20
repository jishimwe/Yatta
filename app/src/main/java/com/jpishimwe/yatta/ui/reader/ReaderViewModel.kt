package com.jpishimwe.yatta.ui.reader

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.ComicSettings
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.scan.CoverThumbnailExtractor
import com.jpishimwe.yatta.data.scan.VolumeAvailability
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.PageFilterSpec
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
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.decode.Prefetcher
import com.jpishimwe.yatta.reader.decode.SpreadCompositor
import com.jpishimwe.yatta.reader.decode.cropBoundsOf
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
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
        private val sourceFactory: ComicSourceFactory,
        private val cache: PageExtractionCache,
        private val thumbnailStore: PageThumbnailStore,
        private val spreadCompositor: SpreadCompositor,
        private val settingsStore: ComicSettingsStore,
        private val appSettingsStore: AppSettingsStore,
        private val filterSettingsStore: FilterSettingsStore,
        private val libraryRepository: LibraryRepository,
        private val coverExtractor: CoverThumbnailExtractor,
        private val volumeAvailability: VolumeAvailability,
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

        /** DB primary key and series ID resolved lazily from [resolveNeighbours]. */
        private var currentComicDbId: Long? = null
        private var currentSeriesId: Long? = null

        /** Neighbour resolution and volume-switch decisions — VM-private, never in UI state. See
         * [VolumeNavigator]'s class KDoc for why it's a plain collaborator, not `@Inject`ed. */
        private val volumeNavigator = VolumeNavigator(libraryRepository)

        /** Per-comic settings persistence + the debounced filter-save pipeline. See
         * [ReaderSettingsPersister]'s class KDoc, especially the debounce subtlety. */
        private val settingsPersister =
            ReaderSettingsPersister(
                settingsStore,
                appSettingsStore,
                filterSettingsStore,
                viewModelScope,
                currentComicId = { currentComicId },
            )

        /**
         * Which rung of [resolveReadingDirection] supplied [ReaderUiState.Loaded.direction],
         * assigned on every [open]. VM-private (same idiom as [VolumeNavigator]'s fields) — the UI
         * never needs to know where the direction came from. [loadMetadataSummary]'s late-arriving
         * `ComicInfo.xml` direction consults this to decide whether it's still allowed to apply, and
         * [setDirection] advances it to [DirectionOrigin.Pinned] so the choice survives a
         * close/reopen.
         */
        private var directionOrigin: DirectionOrigin = DirectionOrigin.AppDefault

        private val _spreadLayout = MutableStateFlow<List<SpreadSlot>?>(null)
        val spreadLayout: StateFlow<List<SpreadSlot>?> = _spreadLayout.asStateFlow()
        private var layoutJob: Job? = null

        private val prefetcher = Prefetcher(scope = viewModelScope, ioDispatcher = ioDispatcher)

        /**
         * Auto-crop boxes for the open comic, keyed by page index. Deliberately a plain map rather
         * than the `LruCache` the plan sketched: it is cleared on every [open], so it is already
         * bounded by one comic's page count, and each entry is four floats — an eviction policy
         * would cost more than it saves. Not persisted; re-deriving a box is one 128 px decode.
         */
        private val cropBoundsCache = mutableMapOf<Int, CropBounds>()

        fun onEvent(event: ReaderEvent) {
            when (event) {
                is ReaderEvent.Open -> open(event.input, startPage = event.startPage)
                is ReaderEvent.PageChanged -> onPageChanged(event.index)
                ReaderEvent.ToggleChrome -> toggleChrome()
                is ReaderEvent.SetReadingMode -> setReadingMode(event.mode, event.auto)
                is ReaderEvent.SetDirection -> setDirection(event.direction)
                ReaderEvent.PromoteDirectionToDefault -> promoteDirectionToDefault()
                is ReaderEvent.SetFitMode -> setFitMode(event.mode)
                is ReaderEvent.OpenAdjacent -> openAdjacent(event.direction)
                is ReaderEvent.ResolveVolumeSwitch -> resolveVolumeSwitch(event.startFromBeginning)
                is ReaderEvent.SetCoverFromPage -> setCoverFromPage(event.pageIndex)
                is ReaderEvent.SetFilter -> setFilter(event.spec)
                ReaderEvent.ResetFilter -> setFilter(PageFilterSpec.None)
                ReaderEvent.SaveFilterAsDefault -> saveFilterAsDefault()
            }
        }

        /** Resolve one page through the open source. Off-thread; returns [PageResult.Failed] if no source. */
        suspend fun loadPage(index: Int): PageResult =
            source?.openPage(index) ?: PageResult.Failed(index, PageError.MissingEntry)

        /**
         * The auto-crop box for [index], analysed on first ask and memoised for the rest of this
         * comic's session. Returns [CropBounds.Full] — the identity crop — when auto-crop is off,
         * when no source is open, or when the page cannot be decoded, so a failure here can only
         * ever mean "no crop", never a broken page.
         *
         * Runs on [ioDispatcher]: it decodes a bitmap, which must not happen on the main thread.
         */
        suspend fun cropBounds(index: Int): CropBounds {
            val state = _uiState.value as? ReaderUiState.Loaded ?: return CropBounds.Full
            if (!state.filterSpec.autoCrop) return CropBounds.Full
            val id = currentComicId ?: return CropBounds.Full
            cropBoundsCache[index]?.let { return it }

            if (loadPage(index) is PageResult.Failed) return CropBounds.Full
            val file = cache.fileFor(id, index).takeIf { it.exists() } ?: return CropBounds.Full
            val bounds = withContext(ioDispatcher) { cropBoundsOf(file) }
            cropBoundsCache[index] = bounds
            return bounds
        }

        /**
         * Returns the full-resolution extracted page file for sharing, extracting it first if it is
         * not yet in the cache. Returns null if no source is open or extraction fails.
         */
        suspend fun pageFileForShare(index: Int): File? {
            val id = currentComicId ?: return null
            if (loadPage(index) is PageResult.Failed) return null
            val file = cache.fileFor(id, index)
            return file.takeIf { it.exists() }
        }

        /**
         * Returns a downscaled thumbnail file for [index], or null if no source is open or the
         * source cannot produce a thumbnail. Delegates to [PageThumbnailStore] which keeps a
         * dedicated small-JPEG cache separate from the full-res reading [PageExtractionCache].
         * Thumbnail traffic never touches the reading cache — reading pages are never evicted.
         */
        suspend fun thumbnailFile(index: Int): File? {
            val id = currentComicId ?: return null
            val src = source ?: return null
            return thumbnailStore.getOrCreate(id, index) { dest -> src.pageThumbnail(index, dest) }
        }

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

        private fun open(
            input: ComicInput,
            isReopening: Boolean = false,
            startPage: Int? = null,
        ) {
            _uiState.value = ReaderUiState.Loading(isReopening = isReopening)
            // Drop any filter edit still debouncing for the comic being left — it must never land
            // against the comic being opened next.
            settingsPersister.resetPendingFilterSave()
            // Crop boxes are per-page of *this* comic; carrying them across an open would apply one
            // page's margins to a different comic's page of the same index.
            cropBoundsCache.clear()
            viewModelScope.launch {
                closeSource()
                val opened =
                    runCatching { sourceFactory.open(input) }
                        .getOrElse { error ->
                            Log.w(TAG, "Failed to open comic: $input", error)
                            _uiState.value = ReaderUiState.Error(errorMessageFor(error, input))
                            return@launch
                        }
                source = opened
                val comicId = comicIdFor(input.uri)
                currentComicId = comicId

                val saved = settingsStore.load(comicId)
                val initialPage = startPage ?: saved?.page ?: 0
                val filterSpec = filterSettingsStore.load(comicId)

                // Hoisted once so both the series-direction lookup (D1 rung 2) and resolveNeighbours
                // share it instead of each doing their own getComicByUri round-trip. A miss (comic
                // not yet scanned, or the lookup failing) must not break opening the comic.
                val comic =
                    runCatching { libraryRepository.getComicByUri(input.uri.toString()) }
                        .getOrNull()
                currentComicDbId = comic?.id
                currentSeriesId = comic?.seriesId
                val seriesDirection =
                    comic?.let {
                        runCatching { libraryRepository.getSeriesDirection(it.seriesId) }
                            .getOrNull()
                    }
                // Hoisted once, same idiom as `comic` above — the direction chain's rung 4 and the
                // reading-mode fallback below both read it, so this covers both with one DataStore
                // read instead of two.
                val appSettings = appSettingsStore.settings.first()
                val resolved =
                    resolveReadingDirection(
                        // Only an explicit user pick pins the direction (persisted as
                        // directionPinned). A direction that merely rode along with saved page
                        // progress — or the placeholder markComicRead() fabricates — is not an
                        // input to the chain; see resolveReadingDirection's KDoc.
                        pinned = saved?.direction?.takeIf { saved.directionPinned },
                        series = seriesDirection,
                        // ComicInfo.xml's direction is applied later, off loadMetadataSummary, so it
                        // never delays the first page paint (D3).
                        source = null,
                        appDefault = appSettings.defaultReadingDirection,
                    )
                directionOrigin = resolved.origin

                _uiState.value =
                    ReaderUiState.Loaded(
                        pageCount = opened.pageCount,
                        currentPage = initialPage,
                        // A never-before-opened comic (no saved ComicSettings row) falls back to the
                        // app-wide default (#36) instead of a hardcoded Single.
                        readingMode = saved?.readingMode ?: appSettings.defaultReadingMode,
                        // Only an explicit mode pick pins the mode (persisted as readingModePinned).
                        // A mode that merely rode along with saved page progress stays unpinned, so
                        // the window-width spread⇄single default still applies (Pillar A / D2a).
                        readingModeUserPinned = saved?.readingModePinned ?: false,
                        direction = resolved.direction,
                        fitMode = saved?.fitMode ?: FitMode.Screen,
                        // Sticky latch seeded from the persisted row (see Loaded.completed's KDoc) —
                        // never re-derived from currentPage here or anywhere else.
                        completed = saved?.completed ?: false,
                        comicKey = comicId,
                        filterSpec = filterSpec,
                    )

                if (saved == null) inferAndApplyReadingMode(opened)
                val currentPage = (_uiState.value as? ReaderUiState.Loaded)?.currentPage ?: 0
                prefetcher.warmAround(opened, currentPage, opened.pageCount)
                computeSpreadLayout(opened)
                resolveNeighbours(comic)
                loadMetadataSummary(opened, comicId)
            }
        }

        /**
         * Best-effort writer/year for `PageActionsSheet`'s identity header — fetched off the main
         * thread and applied after [ReaderUiState.Loaded] is first published, so parsing
         * `ComicInfo.xml` never delays the first page paint. A miss (parse failure, or a source with
         * no metadata) is silent — the header falls back to omitting the line.
         *
         * Also carries rung 3 of [resolveReadingDirection] (D1/D3): `ComicInfo.xml`'s `Manga=`
         * direction is applied here, but only when nothing higher in the chain already won —
         * i.e. [directionOrigin] is still [DirectionOrigin.AppDefault]. It must never overwrite a
         * pinned or series-sourced direction that is already on screen.
         *
         * [comicId] is the comic this job was launched for (D5): boundary over-pull can re-open a
         * different comic in place while this is in flight, so the update is dropped if
         * [ReaderUiState.Loaded.comicKey] no longer matches — otherwise a late callback from comic A
         * could apply comic A's direction (or writer/year) to comic B's on-screen state. The guard
         * is checked twice on purpose: once up front, so the [directionOrigin] side effect is
         * decided and applied exactly once, and again inside the `update` block, whose lambda must
         * stay pure because a lost CAS re-runs it.
         */
        private fun loadMetadataSummary(
            src: ComicSource,
            comicId: String,
        ) {
            viewModelScope.launch(ioDispatcher) {
                val meta = runCatching { src.metadata() }.getOrNull() ?: return@launch
                val sourceDirection = meta.readingDirection

                // Decide *before* the update block, and drop the whole late update on a comic
                // switch — including the VM-private origin bookkeeping, not just the visible
                // direction. StateFlow.update re-evaluates its lambda whenever the CAS loses, so
                // advancing directionOrigin inside it would make the lambda non-idempotent: the
                // retry would see ComicInfo, recompute applyDirection as false, and the winning
                // iteration would silently drop the direction it had already claimed to apply.
                val current = _uiState.value
                if (current !is ReaderUiState.Loaded || current.comicKey != comicId) return@launch
                val applyDirection =
                    sourceDirection != null && directionOrigin == DirectionOrigin.AppDefault
                if (applyDirection) directionOrigin = DirectionOrigin.ComicInfo

                _uiState.update { state ->
                    if (state is ReaderUiState.Loaded && state.comicKey == comicId) {
                        state.copy(
                            writer = meta.writer,
                            year = meta.year,
                            direction =
                                if (applyDirection) sourceDirection else state.direction,
                        )
                    } else {
                        state
                    }
                }
            }
        }

        /**
         * Re-opens the adjacent volume in-place without a nav round-trip. A `Next` target with a
         * saved page > 0 (#24) doesn't open immediately — it publishes
         * [ReaderUiState.Loaded.pendingVolumeSwitch] and waits for [resolveVolumeSwitch] instead, so
         * finishing a volume and continuing into one that's genuinely part-read asks rather than
         * silently resuming there. `Previous`, and a `Next` with no progress, are unaffected. The
         * resolution itself (which input, or whether to prompt) is [VolumeNavigator.resolveAdjacent];
         * the VM stays the only writer of `_uiState`.
         */
        private fun openAdjacent(direction: AdjacentDirection) {
            when (val resolution = volumeNavigator.resolveAdjacent(direction)) {
                null -> return
                is VolumeNavigator.AdjacentResolution.Open ->
                    open(
                        resolution.input,
                        isReopening = true,
                    )
                is VolumeNavigator.AdjacentResolution.Prompt -> {
                    val title = (_uiState.value as? ReaderUiState.Loaded)?.next?.title ?: return
                    _uiState.update { state ->
                        if (state is ReaderUiState.Loaded) {
                            state.copy(
                                pendingVolumeSwitch =
                                    PendingVolumeSwitch(
                                        title,
                                        resolution.savedPage,
                                    ),
                            )
                        } else {
                            state
                        }
                    }
                }
            }
        }

        /** The user's answer to [ReaderUiState.Loaded.pendingVolumeSwitch] — opens the pending next
         * volume at page 0 or its saved page. A stale/absent pending input (e.g. the comic was closed
         * before answering) is a silent no-op, matching [openAdjacent]. */
        private fun resolveVolumeSwitch(startFromBeginning: Boolean) {
            val input = volumeNavigator.resolveVolumeSwitch() ?: return
            open(input, isReopening = true, startPage = if (startFromBeginning) 0 else null)
        }

        /** Regenerates this comic's cover thumbnail from [pageIndex] and writes it to the DB. */
        private fun setCoverFromPage(pageIndex: Int) {
            val comicId = currentComicId ?: return
            val src = source ?: return
            val dbId = currentComicDbId ?: return
            val seriesId = currentSeriesId
            viewModelScope.launch(ioDispatcher) {
                val destFile = coverExtractor.thumbFileFor(comicId)
                val ok = coverExtractor.extractTo(src, comicId, destFile, pageIndex)
                if (!ok) return@launch
                libraryRepository.updateCoverThumb(dbId, destFile.absolutePath)
                if (seriesId != null) libraryRepository.setSeriesCover(seriesId, dbId)
            }
        }

        /**
         * Resolves previous/next volumes from the series DB record for the already-fetched [comic]
         * (hoisted in [open] so the series-direction lookup and this share one `getComicByUri`
         * round-trip). Runs off the main thread; updates [Loaded.previous] / [Loaded.next] after the
         * Loaded state is published. A null [comic] (not in DB) is a silent no-op, matching the
         * previous behaviour — neighbours stay null. The DB read and [VolumeNavigator]'s own field
         * updates live in [VolumeNavigator.resolveNeighbours]; only the `_uiState` write stays here.
         *
         * [comicKey] guards the D5 race: boundary over-pull can re-open a different comic in place
         * while this is in flight, so the update is dropped if it no longer matches
         * [ReaderUiState.Loaded.comicKey] — otherwise a late callback from comic A could stamp comic
         * A's previous/next/seriesVolumeLabel onto comic B's on-screen state.
         */
        private fun resolveNeighbours(comic: Comic?) {
            if (comic == null) return
            val comicKey = currentComicId
            viewModelScope.launch(ioDispatcher) {
                val resolution = volumeNavigator.resolveNeighbours(comic) ?: return@launch
                _uiState.update { state ->
                    if (state is ReaderUiState.Loaded && state.comicKey == comicKey) {
                        state.copy(
                            previous = resolution.previous,
                            next = resolution.next,
                            seriesVolumeLabel = resolution.seriesVolumeLabel,
                            comicId = resolution.comicId,
                        )
                    } else {
                        state
                    }
                }
            }
        }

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
            val before = _uiState.value as? ReaderUiState.Loaded ?: return
            // A genuinely no-op page report must not write state, prefetch, or persist — every
            // reading-mode flip destroys one pager and builds the other, and the fresh pager's
            // settledPage collector emits on collection start, reporting the page the reader was
            // already on (#44). The completed clause is load-bearing, not incidental: a same-page
            // report still has to go through when it is the report that first sets completed (e.g.
            // opening a comic directly onto its last page) — so the skip only applies when the
            // completed latch would not flip, i.e. it's already latched or this isn't the last page.
            if (before.currentPage == index && (before.completed || index < before.pageCount - 1)) {
                return
            }

            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) {
                    // Latch on the way up only — once true, completed must never flip back to
                    // false from a page turn (see Loaded.completed's KDoc).
                    state.copy(
                        currentPage = index,
                        completed = state.completed || index >= state.pageCount - 1,
                    )
                } else {
                    state
                }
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

        /**
         * [auto] = a window-width-driven default switch (see [resolveReadingMode]); it neither pins
         * the mode nor persists it, so a transient resize never pollutes the saved per-comic mode.
         * A manual selection (auto = false) pins the mode and persists it.
         */
        private fun setReadingMode(
            mode: ReadingMode,
            auto: Boolean = false,
        ) {
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) {
                    state.copy(
                        readingMode = mode,
                        readingModeUserPinned = if (auto) state.readingModeUserPinned else true,
                    )
                } else {
                    state
                }
            }
            if (!auto) persistSettings()
        }

        /** An explicit reader-chrome direction pick — the only escape hatch out of the series /
         * `ComicInfo` chain (D1) — pins the direction so it survives a close/reopen and never leaks
         * to sibling volumes. */
        private fun setDirection(direction: ReadingDirection) {
            directionOrigin = DirectionOrigin.Pinned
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

        /** Updates [ReaderUiState.Loaded.filterSpec] immediately (sliders must feel live) and queues
         * it for debounced persistence — see [ReaderSettingsPersister]'s KDoc. A no-op when not
         * [Loaded]. */
        private fun setFilter(spec: PageFilterSpec) {
            var applied = false
            _uiState.update { state ->
                if (state is ReaderUiState.Loaded) {
                    applied = true
                    state.copy(filterSpec = spec)
                } else {
                    state
                }
            }
            if (applied) settingsPersister.queueFilterSave(spec)
        }

        /**
         * Writes the current on-screen [ReaderUiState.Loaded.filterSpec] to the global key
         * (`comicId = null`) — this comic's own per-comic entry is untouched. A no-op when not
         * [Loaded]. See [ReaderSettingsPersister.saveFilterAsDefault].
         */
        private fun saveFilterAsDefault() {
            val state = _uiState.value as? ReaderUiState.Loaded ?: return
            settingsPersister.saveFilterAsDefault(state.filterSpec)
        }

        /** #32/N7: the direction pill's long-press — writes the current on-screen direction to
         * rung 4 of [resolveReadingDirection]'s chain. Deliberately does not touch [directionOrigin]
         * or call [persistSettings]: this is a global write, not a change to this comic's own
         * pin/origin, mirroring [saveFilterAsDefault]'s shape exactly. See
         * [ReaderSettingsPersister.promoteDirectionToDefault]. */
        private fun promoteDirectionToDefault() {
            val state = _uiState.value as? ReaderUiState.Loaded ?: return
            settingsPersister.promoteDirectionToDefault(state.direction)
        }

        private fun persistSettings() {
            val state = _uiState.value as? ReaderUiState.Loaded ?: return
            val comicId = currentComicId ?: return
            settingsPersister.persistSettings(
                comicId = comicId,
                state = state,
                directionPinned = directionOrigin == DirectionOrigin.Pinned,
            )
        }

        private suspend fun closeSource() {
            prefetcher.cancel()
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
            val finalState = _uiState.value as? ReaderUiState.Loaded
            val finalComicId = currentComicId
            val finalDirectionPinned = directionOrigin == DirectionOrigin.Pinned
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
                                // Same latched OR as persistSettings() — see its comment.
                                completed =
                                    finalState.completed ||
                                        finalState.currentPage >= finalState.pageCount - 1,
                                readingModePinned = finalState.readingModeUserPinned,
                                // Same anti-pollution invariant as persistSettings() — see its comment.
                                directionPinned = finalDirectionPinned,
                            ),
                        )
                    }
                }
                toClose?.close()
            }
        }

        /**
         * The message for a failed open. [input] matters as much as [error]: the most common
         * "can't reach it" cause — the drive is out — cannot be recognised from the exception at
         * all, only from the state of the volume (#47).
         */
        private fun errorMessageFor(
            error: Throwable,
            input: ComicInput,
        ): Int =
            when {
                error is UnsupportedComicFormatException && error.isRar5 ->
                    R.string.reader_error_rar5
                error is UnsupportedComicFormatException -> R.string.reader_error_unsupported
                // The library rows survive an uninstall/restore, a revoked grant, an unmounted
                // volume and a moved folder; the file behind them does not. Every comic then fails
                // here, and reporting the generic "couldn't open" gives the user nothing to act on
                // — name the cause and point at the one place that can fix it.
                // See [[saf-grant-recovery-plan]].
                error is SecurityException -> R.string.reader_error_no_access
                // Asked of the platform, not of the exception. An ejected volume surfaces as
                // `IllegalArgumentException: Failed to determine if … is child of …` whose remote
                // FileNotFoundException has been flattened into the *message* by
                // DatabaseUtils.readExceptionFromParcel — no cause is set, so there is nothing in
                // the chain to match on. Verified on device.
                !volumeAvailability.isMounted(input.uri) -> R.string.reader_error_volume_gone
                // Volume is present, so the document itself is gone — deleted, renamed, or moved
                // since the scan. Here the exception *is* the evidence.
                error.hasCauseOfType<FileNotFoundException>() ->
                    R.string.reader_error_unreachable
                else -> R.string.reader_error_open_failed
            }

        private companion object {
            const val TAG = "ReaderViewModel"
            const val WEBTOON_CHECK_PAGES = 3
            const val WEBTOON_RATIO = 2.5f
        }
    }

/**
 * Whether [T] appears anywhere in this throwable's cause chain, itself included.
 *
 * `ContentResolver` reports a provider's failure by rebuilding it from a parcel, which routinely
 * wraps the meaningful exception in a shallower one — so the *top* type is not reliably the type
 * that says what went wrong. Guards against a self-referential chain, which `initCause` permits.
 */
internal inline fun <reified T : Throwable> Throwable.hasCauseOfType(): Boolean {
    var current: Throwable? = this
    val seen = mutableSetOf<Throwable>()
    while (current != null && seen.add(current)) {
        if (current is T) return true
        current = current.cause
    }
    return false
}
