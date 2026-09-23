package com.jpishimwe.yatta.ui.series

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Backs the series sheet (modal-grammar plan Stage 5) — the series' long-overdue promotion to a
 * real sheet, mirroring [com.jpishimwe.yatta.ui.comic.ComicSheetViewModel]'s shape: self-sufficient
 * from just [seriesId] (mark read/unread and rescan are re-implemented here rather than borrowed
 * from `LibraryViewModel`, exactly as `ComicSheetViewModel` doesn't borrow from
 * `SeriesDetailViewModel`), live-subscribed to Room so a mark-read/unread tap reflects
 * immediately.
 *
 * The fetched-metadata decode is redone on every emission rather than split into a separate
 * one-shot tier the way [com.jpishimwe.yatta.domain.comic.ComicDetailLoader] splits its file-IO
 * tier from its Room tier — `getFetchedJson` is itself only a cheap Room column read, not real
 * file IO, so there is no equivalent cost to guard against here.
 */
@HiltViewModel(assistedFactory = SeriesSheetViewModel.Factory::class)
class SeriesSheetViewModel
    @AssistedInject
    constructor(
        @Assisted private val seriesId: Long,
        private val libraryRepository: LibraryRepository,
        private val scanRepository: ScanRepository,
        val paletteCache: CoverPaletteCache,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(seriesId: Long): SeriesSheetViewModel
        }

        private val _uiState = MutableStateFlow<SeriesSheetUiState>(SeriesSheetUiState.Loading)
        val uiState: StateFlow<SeriesSheetUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                libraryRepository.getSeriesById(seriesId).collect { series ->
                    _uiState.value = toState(series)
                }
            }
        }

        private suspend fun toState(series: Series?): SeriesSheetUiState =
            if (series == null) {
                SeriesSheetUiState.Error
            } else {
                SeriesSheetUiState.Loaded(
                    series = series,
                    metadata = loadFetchedMetadata(series.id),
                )
            }

        private suspend fun loadFetchedMetadata(seriesId: Long): SeriesMetadata? =
            libraryRepository.getFetchedMetadata(seriesId)

        fun onEvent(event: SeriesSheetEvent) {
            when (event) {
                // Handled by SeriesSheetContent before dispatch reaches here — see each event's doc.
                SeriesSheetEvent.ReadNext -> {}
                SeriesSheetEvent.MatchMetadata -> {}
                SeriesSheetEvent.Retry -> retry()
                SeriesSheetEvent.MarkRead -> markRead()
                SeriesSheetEvent.RequestMarkUnread -> setConfirmingMarkUnread(true)
                SeriesSheetEvent.CancelMarkUnread -> setConfirmingMarkUnread(false)
                SeriesSheetEvent.MarkUnread -> markUnread()
                SeriesSheetEvent.RescanSeries -> rescan()
            }
        }

        /** A one-shot re-read, for [SeriesSheetEvent.Retry] — the live subscription in [init]
         * already recovers automatically the moment Room emits a non-null row again; this exists
         * so a Retry tap gets its own immediate Loading → outcome beat. */
        private fun retry() {
            _uiState.value = SeriesSheetUiState.Loading
            viewModelScope.launch {
                _uiState.value = toState(libraryRepository.getSeriesById(seriesId).first())
            }
        }

        private fun markRead() {
            viewModelScope.launch { libraryRepository.markSeriesRead(seriesId) }
        }

        private fun markUnread() {
            setConfirmingMarkUnread(false)
            viewModelScope.launch { libraryRepository.markSeriesUnread(seriesId) }
        }

        /** Flips [SeriesSheetUiState.Loaded.isConfirmingMarkUnread] in place — a no-op outside
         * [SeriesSheetUiState.Loaded], which is the only state the tray (and so this request) can
         * ever fire from. */
        private fun setConfirmingMarkUnread(confirming: Boolean) {
            val current = _uiState.value
            if (current is SeriesSheetUiState.Loaded) {
                _uiState.value = current.copy(isConfirmingMarkUnread = confirming)
            }
        }

        /** "Rescan this series" — there is no per-series scan, only per-root, so this rescans the
         * whole library the series lives under. Same pattern as
         * `ComicSheetViewModel.enqueueRescan`/`LibraryViewModel.rescanSeries`. */
        private fun rescan() {
            viewModelScope.launch {
                val library =
                    runCatching { libraryRepository.getLibraryForSeries(seriesId) }.getOrNull()
                        ?: return@launch
                scanRepository.startScan(library.id, library.rootUri)
            }
        }
    }
