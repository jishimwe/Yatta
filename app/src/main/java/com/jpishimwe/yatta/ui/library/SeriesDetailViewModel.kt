package com.jpishimwe.yatta.ui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.MetadataWriteRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.MetadataWriteState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SeriesDetailUiState {
    data object Loading : SeriesDetailUiState

    data class Loaded(
        val series: Series?,
        val comics: List<ComicWithProgress>,
        /** The marquee's subject — the series, its read target, and its decoded metadata. */
        val heroSubject: HeroSubject.Collection? = null,
        /** Non-null only while a metadata write-back is running or has just failed. */
        val writeState: MetadataWriteState? = null,
    ) : SeriesDetailUiState
}

/**
 * Mark-read/unread, set-as-series-cover, and convert used to live here behind `CoverActionsSheet`'s
 * comic case — that sheet is retired (D2, unified-modals). The combined comic sheet's own
 * `ComicSheetViewModel` owns those actions directly now (self-sufficient from just a `comicId`,
 * which stage 6's reader entry point needs), so this VM is left as what it actually is: the
 * series/comics/write-state feed for the grid.
 */
@HiltViewModel
class SeriesDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val libraryRepository: LibraryRepository,
        private val metadataWriteRepository: MetadataWriteRepository,
        private val scanRepository: ScanRepository,
        val paletteCache: CoverPaletteCache,
    ) : ViewModel() {
        private val seriesId: Long = checkNotNull(savedStateHandle["seriesId"])

        val uiState: StateFlow<SeriesDetailUiState> =
            combine(
                libraryRepository.getSeriesById(seriesId),
                libraryRepository.getComicsForSeries(seriesId),
                metadataWriteRepository.writeState(seriesId),
            ) { series, comics, writeState ->
                val heroSubject =
                    series?.let {
                        HeroSubject.Collection(
                            series = it,
                            next = selectReadTarget(comics),
                            metadata = libraryRepository.getFetchedMetadata(it.id),
                        )
                    }
                SeriesDetailUiState.Loaded(
                    series = series,
                    comics = comics,
                    heroSubject = heroSubject,
                    writeState =
                        writeState.takeIf { it.running || it.error != null || it.failed > 0 },
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SeriesDetailUiState.Loading,
            )

        /** Empty-series "Rescan library" (item 5, series-page review): there is no per-series
         * scan, only per-root, so this rescans the whole library the series lives under — same
         * pattern as `LibraryViewModel.rescanSeries`. A series with zero comics still has a
         * `series_id` row (and thus a resolvable library) until the next scan prunes it, so this
         * resolves even from the empty state it's shown on. */
        fun rescanLibrary() {
            viewModelScope.launch {
                val library = libraryRepository.getLibraryForSeries(seriesId) ?: return@launch
                scanRepository.startScan(library.id, library.rootUri)
            }
        }
    }
