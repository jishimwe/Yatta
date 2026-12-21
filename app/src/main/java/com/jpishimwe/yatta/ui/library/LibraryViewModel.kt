package com.jpishimwe.yatta.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.RestoreDetector
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.SeriesRenormalizer
import com.jpishimwe.yatta.data.scan.LibraryHealthChecker
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.HeroSubjects
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryHealth
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.model.RelinkResult
import com.jpishimwe.yatta.model.ScanState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface LibraryUiState {
    data object Loading : LibraryUiState

    data object Empty : LibraryUiState

    data class Loaded(
        val libraries: List<Library>,
        val series: List<Series>,
        val scanState: ScanState?,
        val searchQuery: String = "",
        val continueReading: List<ComicWithProgress> = emptyList(),
        val recentlyAdded: List<ComicWithProgress> = emptyList(),
        /** The marquee's pages, metadata already decoded — see [selectHeroSubjects]. */
        val heroSubjects: HeroSubjects? = null,
        /** Per-root facts for the Manage Libraries sheet (task 20) — keyed by [Library.id]. */
        val libraryStats: Map<Long, LibraryStats> = emptyMap(),
        /** Per-root reachability, keyed by [Library.id] — see [LibraryHealth]. */
        val libraryHealth: Map<Long, LibraryHealth> = emptyMap(),
    ) : LibraryUiState
}

/** Stats and health travel together so the outer `combine` stays within its 5-flow overload. */
private data class PerRootFacts(
    val stats: Map<Long, LibraryStats>,
    val health: Map<Long, LibraryHealth>,
)

/** Combines one [ScanState] per root into a single banner. */
fun aggregateScanState(states: List<ScanState>): ScanState =
    ScanState(
        running = states.any { it.running },
        done = states.sumOf { it.done },
        total = states.sumOf { it.total },
        error = states.firstNotNullOfOrNull { it.error },
    )

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
        private val scanRepository: ScanRepository,
        private val seriesRenormalizer: SeriesRenormalizer,
        private val libraryHealthChecker: LibraryHealthChecker,
        private val restoreDetector: RestoreDetector,
        val paletteCache: CoverPaletteCache,
    ) : ViewModel() {
        private val searchQuery = MutableStateFlow("")

        /** Bumped after a re-link so health re-evaluates; grants change outside any Room write. */
        private val healthRefresh = MutableStateFlow(0L)

        private val _relinkError = MutableStateFlow<String?>(null)
        val relinkError: StateFlow<String?> = _relinkError

        private val _openComic = MutableSharedFlow<ComicWithProgress>(extraBufferCapacity = 1)
        val openComic: SharedFlow<ComicWithProgress> = _openComic.asSharedFlow()

        init {
            viewModelScope.launch {
                seriesRenormalizer.renormalizeIfNeeded()
            }
            // Must run before the user can add a root, or a fresh install that later gains one
            // would classify as Restored — see RestoreDetector.detect.
            viewModelScope.launch { restoreDetector.detect() }
        }

        val uiState: StateFlow<LibraryUiState> =
            libraryRepository
                .getLibraries()
                .flatMapLatest { libraries ->
                    if (libraries.isEmpty()) return@flatMapLatest flowOf(LibraryUiState.Empty)

                    val libraryStatsFlow: Flow<Map<Long, LibraryStats>> =
                        combine(
                            libraries.map { lib ->
                                libraryRepository.getLibraryStats(lib.id).map { lib.id to it }
                            },
                        ) { pairs -> pairs.toMap() }

                    // Health is not a Room fact — a grant can be revoked with no write to observe —
                    // so it rides the stats flow plus an explicit refresh signal.
                    val perRootFlow: Flow<PerRootFacts> =
                        combine(libraryStatsFlow, healthRefresh) { stats, _ -> stats }
                            .map { stats ->
                                PerRootFacts(
                                    stats = stats,
                                    health =
                                        libraries.associate {
                                            it.id to libraryHealthChecker.health(it.rootUri)
                                        },
                                )
                            }

                    combine(
                        searchQuery.flatMapLatest { q ->
                            if (q.isBlank()) {
                                libraryRepository.getAllSeries()
                            } else {
                                libraryRepository.searchAllSeries(q)
                            }
                        },
                        combine(libraries.map { scanRepository.scanState(it.id) }) { states ->
                            aggregateScanState(states.toList())
                        },
                        libraryRepository.getAllContinueReading(),
                        libraryRepository.getAllRecentlyAdded(limit = 200),
                        perRootFlow,
                    ) { series, scanState, continueReading, recentlyAdded, perRoot ->
                        // `fetched_json` is decoded for the handful of series the hero actually
                        // shows, never per row: adding the column to the four list queries would
                        // deserialize JSON for every series on every emission.
                        val heroSubjects =
                            selectHeroSubjects(continueReading, recentlyAdded, series)
                                ?.let { subjects ->
                                    subjects.withMetadata(
                                        subjects.seriesIds().associateWith {
                                            libraryRepository.getFetchedMetadata(it)
                                        },
                                    )
                                }

                        LibraryUiState.Loaded(
                            libraries = libraries,
                            series = series,
                            scanState = scanState.takeIf { it.running || it.error != null },
                            searchQuery = searchQuery.value,
                            continueReading = continueReading,
                            recentlyAdded = recentlyAdded,
                            heroSubjects = heroSubjects,
                            libraryStats = perRoot.stats,
                            libraryHealth = perRoot.health,
                        )
                    }
                }.stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = LibraryUiState.Loading,
                )

        fun onSearchQueryChanged(query: String) {
            searchQuery.value = query
        }

        fun onAddLibraryRoot(
            rootUri: String,
            displayName: String,
        ) {
            viewModelScope.launch {
                val libraryId = libraryRepository.addLibraryRoot(rootUri, displayName)
                scanRepository.startScan(libraryId, rootUri)
            }
        }

        fun onStartScan() {
            val state = uiState.value as? LibraryUiState.Loaded ?: return
            viewModelScope.launch {
                state.libraries.forEach { scanRepository.startScan(it.id, it.rootUri) }
            }
        }

        fun rescanLibrary(library: Library) {
            viewModelScope.launch { scanRepository.startScan(library.id, library.rootUri) }
        }

        fun onRemoveLibrary(libraryId: Long) {
            viewModelScope.launch { libraryRepository.removeLibrary(libraryId) }
        }

        /**
         * Re-points a grantless root at a freshly picked tree and rescans it. The rescan is what
         * reconciles the comics beneath it; re-linking alone only restores access.
         */
        fun onRelinkLibrary(
            libraryId: Long,
            newRootUri: String,
            displayName: String,
        ) {
            viewModelScope.launch {
                when (
                    val result =
                        libraryRepository.relinkLibrary(
                            libraryId,
                            newRootUri,
                            displayName,
                        )
                ) {
                    is RelinkResult.Success -> {
                        _relinkError.value = null
                        scanRepository.startScan(libraryId, newRootUri)
                    }
                    is RelinkResult.AlreadyLinked -> _relinkError.value = result.existingName
                    is RelinkResult.NotFound -> _relinkError.value = null
                }
                // Whatever happened, the grant table moved — the picker just ran.
                healthRefresh.value = System.currentTimeMillis()
            }
        }

        fun onDismissRelinkError() {
            _relinkError.value = null
        }

        fun onLibraryGrantChanged() {
            healthRefresh.value = System.currentTimeMillis()
        }

        fun onSeriesRead(seriesId: Long) {
            viewModelScope.launch {
                val comics = libraryRepository.getComicsForSeries(seriesId).first()
                val target = selectReadTarget(comics)
                if (target != null) {
                    _openComic.emit(target)
                }
            }
        }
    }
