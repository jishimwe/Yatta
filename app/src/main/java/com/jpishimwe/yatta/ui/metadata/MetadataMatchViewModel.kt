package com.jpishimwe.yatta.ui.metadata

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.MetadataWriteRepository
import com.jpishimwe.yatta.data.metadata.MetadataProvider
import com.jpishimwe.yatta.data.metadata.SeriesQueryNormalizer
import com.jpishimwe.yatta.data.metadata.match.EditionDetector
import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.data.metadata.match.MatchScorer
import com.jpishimwe.yatta.data.metadata.match.VolumeMatcher
import com.jpishimwe.yatta.data.metadata.write.MetadataDiff
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteItem
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.domain.comic.ComicDetailLoader
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage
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

/**
 * Drives the two-step "Find metadata" flow with fuzzy candidate scoring and preselection.
 */
@HiltViewModel(assistedFactory = MetadataMatchViewModel.Factory::class)
class MetadataMatchViewModel
    @AssistedInject
    constructor(
        @Assisted private val seriesId: Long,
        private val libraryRepository: LibraryRepository,
        private val metadataProvider: MetadataProvider,
        private val metadataWriteRepository: MetadataWriteRepository,
        private val comicDetailLoader: ComicDetailLoader,
        private val appSettingsStore: AppSettingsStore,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(seriesId: Long): MetadataMatchViewModel
        }

        private var libraryId: Long = -1L
        private var rawSeriesName: String = ""

        /** Read once per sheet open (A1/D1) — matches the write-back worker's "once per run". */
        private var titleLanguage: TitleLanguage = TitleLanguage.English

        /**
         * The edition qualifier parsed from the local series name (e.g. "Deluxe Edition"), or null.
         */
        private var editionLabel: String? = null

        private val _uiState =
            MutableStateFlow<MetadataMatchUiState>(MetadataMatchUiState.Search(query = ""))
        val uiState: StateFlow<MetadataMatchUiState> = _uiState.asStateFlow()

        private val _matchCommitted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val matchCommitted: SharedFlow<Unit> = _matchCommitted.asSharedFlow()

        init {
            viewModelScope.launch {
                val series = libraryRepository.getSeriesById(seriesId).first()
                libraryId = series?.libraryId ?: -1L
                rawSeriesName = series?.name.orEmpty()
                editionLabel = EditionDetector.detect(rawSeriesName)
                titleLanguage = appSettingsStore.settings.first().titleLanguage
                val query = SeriesQueryNormalizer.normalize(rawSeriesName)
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
                is MetadataMatchEvent.SetSeriesOnlyForAll ->
                    updateAllEntries { it.copy(applySeriesOnly = event.enabled) }
                is MetadataMatchEvent.RemapVolume ->
                    updateEntry(event.comicId) {
                        it.copy(matchedVolume = event.volume, chapterCount = null)
                    }
                is MetadataMatchEvent.OpenDiff -> openDiff(event.comicId)
                MetadataMatchEvent.CloseDiff -> closeDiff()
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
                metadataProvider.search(query, titleLanguage).fold(
                    onSuccess = { results ->
                        val latest = searchState() ?: return@fold
                        val (scoredResults, preselectedId) =
                            MatchScorer.scoreAndRank(
                                query,
                                results,
                            )
                        val sortedResults = scoredResults.map { it.metadata }
                        _uiState.value =
                            latest.copy(
                                results = sortedResults,
                                scoredResults = scoredResults,
                                preselectedId = preselectedId,
                                isSearching = false,
                            )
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
                val lockedFieldsByComicId = libraryRepository.getLockedFieldsForSeries(seriesId)
                metadataProvider.aggregate(result.id).fold(
                    onSuccess = { aggregate ->
                        val plan = VolumeMatcher.match(comics, aggregate)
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
                                        lockedFields = lockedFieldsByComicId[comic.id].orEmpty(),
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
                                isCountSane = plan.isCountSane,
                                localCount = plan.localCount,
                                providerCount = plan.providerCount,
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

        private fun updateAllEntries(transform: (MatchEntry) -> MatchEntry) {
            val review = _uiState.value as? MetadataMatchUiState.Review ?: return
            _uiState.value =
                review.copy(entries = review.entries.map { it.copy(entry = transform(it.entry)) })
        }

        private fun openDiff(comicId: Long) {
            val review = _uiState.value as? MetadataMatchUiState.Review ?: return
            val reviewEntry = review.entries.firstOrNull { it.comic.id == comicId } ?: return
            _uiState.value = review.copy(openDiff = ComicDiffState.Loading(comicId))
            viewModelScope.launch {
                val fileDetail = comicDetailLoader.loadFile(reviewEntry.comic)
                val item =
                    MetadataWriteItem(
                        comicId = reviewEntry.comic.id,
                        uri = reviewEntry.comic.fileUri,
                        format = reviewEntry.comic.format,
                        matchedVolume = reviewEntry.entry.matchedVolume,
                        chapterCount = reviewEntry.entry.chapterCount,
                        chapterNumber =
                            reviewEntry.entry.matchedByChapter
                                .takeIf { it }
                                ?.let { reviewEntry.entry.issueNumber },
                        applySeriesOnly = reviewEntry.entry.applySeriesOnly,
                        lockedFields = reviewEntry.lockedFields,
                    )
                val current = _uiState.value as? MetadataMatchUiState.Review ?: return@launch
                val fields = MetadataDiff.project(current.series, item, fileDetail.metadata)
                _uiState.value = current.copy(openDiff = ComicDiffState.Loaded(comicId, fields))
            }
        }

        private fun closeDiff() {
            val review = _uiState.value as? MetadataMatchUiState.Review ?: return
            _uiState.value = review.copy(openDiff = null)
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
                            chapterNumber =
                                reviewEntry.entry.matchedByChapter
                                    .takeIf { it }
                                    ?.let { reviewEntry.entry.issueNumber },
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
