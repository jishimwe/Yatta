package com.jpishimwe.yatta.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryStats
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
        /** Per-root facts for the Manage Libraries sheet (task 20) — keyed by [Library.id]. */
        val libraryStats: Map<Long, LibraryStats> = emptyMap(),
    ) : LibraryUiState
}

/** Combines one [ScanState] per root into a single banner: running if any root is scanning, done/
 * total summed across roots, and the first non-null error (roots scan independently, so at most
 * one is likely to be showing at once in practice). */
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
        val paletteCache: CoverPaletteCache,
    ) : ViewModel() {
        private val searchQuery = MutableStateFlow("")

        private val _openComic = MutableSharedFlow<ComicWithProgress>(extraBufferCapacity = 1)
        val openComic: SharedFlow<ComicWithProgress> = _openComic.asSharedFlow()

        val uiState: StateFlow<LibraryUiState> =
            libraryRepository
                .getLibraries()
                .flatMapLatest { libraries ->
                    if (libraries.isEmpty()) return@flatMapLatest flowOf(LibraryUiState.Empty)

                    // Broken out with an explicit type: nesting this combine(...) inline in the
                    // 5-argument combine below defeats Kotlin's inference (the compiler can't
                    // solve the outer call's T5 and this call's own R simultaneously).
                    val libraryStatsFlow: Flow<Map<Long, LibraryStats>> =
                        combine(
                            libraries.map { lib ->
                                libraryRepository.getLibraryStats(lib.id).map { lib.id to it }
                            },
                        ) { pairs -> pairs.toMap() }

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
                        libraryStatsFlow,
                    ) { series, scanState, continueReading, recentlyAdded, libraryStats ->
                        LibraryUiState.Loaded(
                            libraries = libraries,
                            series = series,
                            scanState = scanState.takeIf { it.running || it.error != null },
                            searchQuery = searchQuery.value,
                            continueReading = continueReading,
                            recentlyAdded = recentlyAdded,
                            libraryStats = libraryStats,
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

        /** Per-root rescan from the Manage Libraries sheet (task 22, polish-18) — [onStartScan]
         * rescans every root; this is the same call scoped to one. */
        fun rescanLibrary(library: Library) {
            viewModelScope.launch { scanRepository.startScan(library.id, library.rootUri) }
        }

        fun onRemoveLibrary(libraryId: Long) {
            viewModelScope.launch { libraryRepository.removeLibrary(libraryId) }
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

        fun markSeriesRead(seriesId: Long) {
            viewModelScope.launch { libraryRepository.markSeriesRead(seriesId) }
        }

        fun markSeriesUnread(seriesId: Long) {
            viewModelScope.launch { libraryRepository.markSeriesUnread(seriesId) }
        }

        /** "Rescan this series" (task 18, polish-18) — there is no per-series scan, only per-root
         * (`ScanRepository.startScan`'s unique work is keyed on the library, not the series), so
         * this rescans the whole library the series lives under. Same pattern as
         * `ComicSheetViewModel.enqueueRescan` after a metadata save. */
        fun rescanSeries(seriesId: Long) {
            viewModelScope.launch {
                val library = libraryRepository.getLibraryForSeries(seriesId) ?: return@launch
                scanRepository.startScan(library.id, library.rootUri)
            }
        }
    }
