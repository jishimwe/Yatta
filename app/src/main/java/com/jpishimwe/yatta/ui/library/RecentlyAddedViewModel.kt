package com.jpishimwe.yatta.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.model.Series
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

sealed interface RecentlyAddedUiState {
    data object Loading : RecentlyAddedUiState

    data object Empty : RecentlyAddedUiState

    data class Loaded(
        val series: List<Series>,
    ) : RecentlyAddedUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RecentlyAddedViewModel
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
    ) : ViewModel() {
        val uiState: StateFlow<RecentlyAddedUiState> =
            libraryRepository
                .getLibraries()
                .flatMapLatest { libraries ->
                    val lib =
                        libraries.firstOrNull()
                            ?: return@flatMapLatest flowOf(RecentlyAddedUiState.Empty)
                    combine(
                        libraryRepository.getRecentlyAdded(lib.id, limit = 200),
                        libraryRepository.getSeriesForLibrary(lib.id),
                    ) { recentlyAdded, seriesList ->
                        val recentSeries = selectRecentlyAddedSeries(recentlyAdded, seriesList)
                        if (recentSeries.isEmpty()) {
                            RecentlyAddedUiState.Empty
                        } else {
                            RecentlyAddedUiState.Loaded(recentSeries)
                        }
                    }
                }.stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.WhileSubscribed(5_000),
                    initialValue = RecentlyAddedUiState.Loading,
                )
    }
