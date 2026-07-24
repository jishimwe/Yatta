package com.jpishimwe.yatta.ui.metadata

import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.data.metadata.match.ScoredResult
import com.jpishimwe.yatta.data.metadata.write.MetadataFieldDiff
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata

// The match flow's contract: what it can be in, and what can be done to it.

/**
 * One local comic paired with its [MatchEntry] for the review list.
 */
data class MatchReviewEntry(
    val comic: Comic,
    val entry: MatchEntry,
    val lockedFields: Set<MetadataField> = emptySet(),
)

/**
 * A volume's per-field diff, opened lazily from match mode.
 */
sealed interface ComicDiffState {
    val comicId: Long

    data class Loading(
        override val comicId: Long,
    ) : ComicDiffState

    data class Loaded(
        override val comicId: Long,
        val fields: List<MetadataFieldDiff>,
    ) : ComicDiffState
}

sealed interface MetadataMatchUiState {
    data class Search(
        val query: String,
        val results: List<SeriesMetadata> = emptyList(),
        val scoredResults: List<ScoredResult> = emptyList(),
        val preselectedId: String? = null,
        val isSearching: Boolean = false,
        val error: String? = null,
    ) : MetadataMatchUiState

    data class Review(
        val series: SeriesMetadata,
        val entries: List<MatchReviewEntry> = emptyList(),
        val availableVolumes: List<String> = emptyList(),
        /**
         * Non-null when the local series is a republished edition ("Deluxe Edition", "Omnibus", …)
         * whose volume numbering can't be matched onto the provider's.
         */
        val editionLabel: String? = null,
        val isCountSane: Boolean = true,
        val localCount: Int = 0,
        val providerCount: Int = 0,
        val isLoading: Boolean = false,
        val error: String? = null,
        /** The volume whose diff sheet is open, if any. */
        val openDiff: ComicDiffState? = null,
    ) : MetadataMatchUiState {
        /** How many volumes the write-back would touch — the number Confirm is about. */
        val includedCount: Int get() = entries.count { !it.entry.skipped }

        /**
         * Included volumes the provider had no volume for.
         */
        val unmatchedCount: Int
            get() = entries.count { !it.entry.skipped && it.entry.matchedVolume == null }

        /**
         * Included volumes with at least one locked field.
         */
        val lockedCount: Int
            get() = entries.count { !it.entry.skipped && it.lockedFields.isNotEmpty() }

        val seriesOnly: Boolean
            get() = entries.isNotEmpty() && entries.all { it.entry.applySeriesOnly }
    }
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

    data class SetSeriesOnlyForAll(
        val enabled: Boolean,
    ) : MetadataMatchEvent

    data class RemapVolume(
        val comicId: Long,
        val volume: String?,
    ) : MetadataMatchEvent

    data class OpenDiff(
        val comicId: Long,
    ) : MetadataMatchEvent

    data object CloseDiff : MetadataMatchEvent

    data object ConfirmWriteBack : MetadataMatchEvent
}
