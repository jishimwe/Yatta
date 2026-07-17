package com.jpishimwe.yatta.ui.metadata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.MetadataWriteRepository
import com.jpishimwe.yatta.data.metadata.MetadataProvider
import com.jpishimwe.yatta.data.metadata.SeriesQueryNormalizer
import com.jpishimwe.yatta.data.metadata.match.EditionDetector
import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.data.metadata.match.VolumeMatcher
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteItem
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.SeriesMetadata
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** One local comic paired with its [MatchEntry] for the review list. */
data class MatchReviewEntry(
    val comic: Comic,
    val entry: MatchEntry,
)

sealed interface MetadataMatchUiState {
    data class Search(
        val query: String,
        val results: List<SeriesMetadata> = emptyList(),
        val isSearching: Boolean = false,
        val error: String? = null,
    ) : MetadataMatchUiState

    data class Review(
        val series: SeriesMetadata,
        val entries: List<MatchReviewEntry> = emptyList(),
        val availableVolumes: List<String> = emptyList(),
        /**
         * Non-null when the local series is a republished edition ("Deluxe Edition", "Omnibus", …)
         * whose volume numbering can't be matched onto the provider's. Entries default to
         * `applySeriesOnly` and the review UI shows an explanatory banner. Holds the edition label.
         */
        val editionLabel: String? = null,
        val isLoading: Boolean = false,
        val error: String? = null,
    ) : MetadataMatchUiState
}

sealed interface MetadataMatchEvent {
    data class QueryChanged(
        val query: String,
    ) : MetadataMatchEvent

    data object Search : MetadataMatchEvent

    data class ResultSelected(
        val result: SeriesMetadata,
    ) : MetadataMatchEvent

    data object BackToSearch : MetadataMatchEvent

    data class ToggleSkip(
        val comicId: Long,
    ) : MetadataMatchEvent

    data class ToggleSeriesOnly(
        val comicId: Long,
    ) : MetadataMatchEvent

    data class RemapVolume(
        val comicId: Long,
        val volume: String?,
    ) : MetadataMatchEvent

    data object ConfirmWriteBack : MetadataMatchEvent
}

/**
 * Drives the two-step "Find metadata" flow: free-text [MetadataMatchUiState.Search] against
 * [MetadataProvider], then — once a result is picked — [MetadataMatchUiState.Review] of the
 * [VolumeMatcher] plan against the series' local comics. [MetadataMatchEvent.ConfirmWriteBack] hands
 * the confirmed plan to [MetadataWriteRepository] (which runs it in [com.jpishimwe.yatta.data.scan.MetadataWriteWorker])
 * and fires [matchCommitted] so the caller can leave the flow — `SeriesDetail` shows the progress
 * from there (reusing the scan-progress banner pattern).
 *
 * Assisted-injected on [seriesId] rather than reading it from a `SavedStateHandle` nav arg, matching
 * [MetadataEditViewModel]: the flow is becoming a mode on `SeriesDetail` plus a sheet, so there is no
 * longer a nav destination to carry the arg.
 *
 * This costs less than it looks like it should. [_uiState] is a plain flow that [init] resets to
 * [MetadataMatchUiState.Search], so a half-finished review was *never* restored — the handle carried
 * only [seriesId]. Process death drops the user at the search step today and will drop them on plain
 * `SeriesDetail` once the flow is a sheet; the review itself was always lost either way, and nothing
 * is written until Confirm.
 */
@HiltViewModel(assistedFactory = MetadataMatchViewModel.Factory::class)
class MetadataMatchViewModel
    @AssistedInject
    constructor(
        @Assisted private val seriesId: Long,
        private val libraryRepository: LibraryRepository,
        private val metadataProvider: MetadataProvider,
        private val metadataWriteRepository: MetadataWriteRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(seriesId: Long): MetadataMatchViewModel
        }

        private var libraryId: Long = -1L

        /**
         * The edition qualifier parsed from the local series name (e.g. "Deluxe Edition"), or null.
         * Its volumes don't line up with the provider's original numbering, so a detected edition
         * defaults every match entry to "series info only" — see [selectResult].
         */
        private var editionLabel: String? = null

        private val _uiState =
            MutableStateFlow<MetadataMatchUiState>(MetadataMatchUiState.Search(query = ""))
        val uiState: StateFlow<MetadataMatchUiState> = _uiState.asStateFlow()

        /**
         * Fires once the confirmed plan is the worker's problem — the flow is over and the caller
         * should leave it. Named for what happened, not for the pop it used to trigger: after the
         * flow becomes a mode there is no destination to pop.
         */
        private val _matchCommitted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val matchCommitted: SharedFlow<Unit> = _matchCommitted.asSharedFlow()

        init {
            viewModelScope.launch {
                val series = libraryRepository.getSeriesById(seriesId).first()
                libraryId = series?.libraryId ?: -1L
                editionLabel = EditionDetector.detect(series?.name.orEmpty())
                // Search MangaDex with the base title, not the raw parsed name: edition/format
                // qualifiers ("Deluxe Edition", "Omnibus", "Digital", …) are the main reason the
                // seed fails to match. The field stays editable so the user can refine.
                val query = SeriesQueryNormalizer.normalize(series?.name.orEmpty())
                _uiState.value = MetadataMatchUiState.Search(query = query)
                if (query.isNotBlank()) runSearch(query)
            }
        }

        fun onEvent(event: MetadataMatchEvent) {
            when (event) {
                is MetadataMatchEvent.QueryChanged -> updateQuery(event.query)
                MetadataMatchEvent.Search -> searchState()?.let { runSearch(it.query) }
                is MetadataMatchEvent.ResultSelected -> selectResult(event.result)
                MetadataMatchEvent.BackToSearch -> backToSearch()
                is MetadataMatchEvent.ToggleSkip ->
                    updateEntry(event.comicId) { it.copy(skipped = !it.skipped) }
                is MetadataMatchEvent.ToggleSeriesOnly ->
                    updateEntry(event.comicId) { it.copy(applySeriesOnly = !it.applySeriesOnly) }
                is MetadataMatchEvent.RemapVolume ->
                    updateEntry(event.comicId) {
                        it.copy(matchedVolume = event.volume, chapterCount = null)
                    }
                MetadataMatchEvent.ConfirmWriteBack -> confirmWriteBack()
            }
        }

        private fun searchState() = _uiState.value as? MetadataMatchUiState.Search

        private fun updateQuery(query: String) {
            val current = searchState() ?: return
            _uiState.value = current.copy(query = query)
        }

        private fun runSearch(query: String) {
            if (query.isBlank()) return
            val current = searchState() ?: return
            _uiState.value = current.copy(query = query, isSearching = true, error = null)
            viewModelScope.launch {
                metadataProvider.search(query).fold(
                    onSuccess = { results ->
                        val latest = searchState() ?: return@fold
                        _uiState.value = latest.copy(results = results, isSearching = false)
                    },
                    onFailure = { e ->
                        val latest = searchState() ?: return@fold
                        _uiState.value = latest.copy(isSearching = false, error = e.message)
                    },
                )
            }
        }

        private fun backToSearch() {
            val review = _uiState.value as? MetadataMatchUiState.Review ?: return
            _uiState.value = MetadataMatchUiState.Search(query = review.series.title)
        }

        private fun selectResult(result: SeriesMetadata) {
            _uiState.value = MetadataMatchUiState.Review(series = result, isLoading = true)
            viewModelScope.launch {
                val comics = libraryRepository.getComicsForSeries(seriesId).first().map { it.comic }
                metadataProvider.aggregate(result.id).fold(
                    onSuccess = { aggregate ->
                        val plan = VolumeMatcher.match(comics, aggregate)
                        // A republished edition (Deluxe/Omnibus/…) is numbered differently from the
                        // provider's original volumes, so its 1:1 volume match would be wrong. Keep
                        // the user's own volume numbers by defaulting every entry to series-info-only;
                        // the matched volume is still populated so the user can opt back in per entry.
                        val isEdition = editionLabel != null
                        val entries =
                            comics
                                .map { comic ->
                                    val entry = plan.entries.first { it.comicId == comic.id }
                                    MatchReviewEntry(
                                        comic = comic,
                                        entry =
                                            if (isEdition) {
                                                entry.copy(
                                                    applySeriesOnly = true,
                                                )
                                            } else {
                                                entry
                                            },
                                    )
                                }.sortedBy { it.comic.issueNumber ?: Float.MAX_VALUE }
                        _uiState.value =
                            MetadataMatchUiState.Review(
                                series = result,
                                entries = entries,
                                availableVolumes =
                                    aggregate.volumes
                                        .map { it.volume }
                                        .filter { it != "none" }
                                        .sortedBy { it.toIntOrNull() ?: Int.MAX_VALUE },
                                editionLabel = editionLabel,
                                isLoading = false,
                            )
                    },
                    onFailure = { e ->
                        _uiState.value =
                            MetadataMatchUiState.Review(
                                series = result,
                                isLoading = false,
                                error = e.message,
                            )
                    },
                )
            }
        }

        private fun updateEntry(
            comicId: Long,
            transform: (MatchEntry) -> MatchEntry,
        ) {
            val review = _uiState.value as? MetadataMatchUiState.Review ?: return
            _uiState.value =
                review.copy(
                    entries =
                        review.entries.map {
                            if (it.comic.id == comicId) it.copy(entry = transform(it.entry)) else it
                        },
                )
        }

        private fun confirmWriteBack() {
            val review = _uiState.value as? MetadataMatchUiState.Review ?: return
            if (libraryId == -1L) return
            val items =
                review.entries
                    .filterNot { it.entry.skipped }
                    .map { reviewEntry ->
                        MetadataWriteItem(
                            comicId = reviewEntry.comic.id,
                            uri = reviewEntry.comic.fileUri,
                            format = reviewEntry.comic.format,
                            matchedVolume = reviewEntry.entry.matchedVolume,
                            chapterCount = reviewEntry.entry.chapterCount,
                            applySeriesOnly = reviewEntry.entry.applySeriesOnly,
                        )
                    }
            if (items.isEmpty()) return
            metadataWriteRepository.enqueueWriteBack(
                MetadataWritePlan(
                    seriesId = seriesId,
                    libraryId = libraryId,
                    series = review.series,
                    items = items,
                ),
            )
            _matchCommitted.tryEmit(Unit)
        }
    }
