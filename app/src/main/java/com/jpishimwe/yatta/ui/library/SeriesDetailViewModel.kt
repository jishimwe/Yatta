package com.jpishimwe.yatta.ui.library

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface SeriesDetailUiState {
    data object Loading : SeriesDetailUiState

    data class Loaded(
        val series: Series?,
        val comics: List<ComicWithProgress>,
    ) : SeriesDetailUiState
}

@HiltViewModel
class SeriesDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val libraryRepository: LibraryRepository,
        val paletteCache: CoverPaletteCache,
    ) : ViewModel() {
        private val seriesId: Long = checkNotNull(savedStateHandle["seriesId"])

        val uiState: StateFlow<SeriesDetailUiState> =
            combine(
                libraryRepository.getSeriesById(seriesId),
                libraryRepository.getComicsForSeries(seriesId),
            ) { series, comics ->
                SeriesDetailUiState.Loaded(series = series, comics = comics)
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SeriesDetailUiState.Loading,
            )
    }
