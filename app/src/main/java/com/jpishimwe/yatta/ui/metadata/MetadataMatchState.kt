package com.jpishimwe.yatta.ui.metadata

import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.data.metadata.write.MetadataFieldDiff
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata

// The match flow's contract: what it can be in, and what can be done to it. Split out of
// MetadataMatchViewModel because the flow is no longer one screen — the search sheet, the grid's
// match mode, the tiles, and the bar all speak these types, and only the ViewModel cares how they
// are produced.

/**
 * One local comic paired with its [MatchEntry] for the review list.
 *
 * [lockedFields] is read from Room once when the review is built (match-review-diff plan Stage 2) —
 * the same `comics.locked_fields` [MetadataWriteWorker][com.jpishimwe.yatta.data.scan.MetadataWriteWorker]
 * re-reads fresh per item at write time, shown here so a lock's effect is visible *before* the write
 * rather than discovered afterwards.
 */
data class MatchReviewEntry(
    val comic: Comic,
    val entry: MatchEntry,
    val lockedFields: Set<MetadataField> = emptySet(),
)

/**
 * A volume's per-field diff, opened lazily from match mode (match-review-diff plan Stage 3) — the
 * opt-in file-IO tier a caller has to explicitly ask for by opening one row, never loaded for a
 * whole grid up front.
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
        /** The volume whose diff sheet is open, if any (match-review-diff plan Stage 3). */
        val openDiff: ComicDiffState? = null,
    ) : MetadataMatchUiState {
        /** How many volumes the write-back would touch — the number Confirm is about. */
        val includedCount: Int get() = entries.count { !it.entry.skipped }

        /**
         * Included volumes the provider had no volume for. Harmless when [seriesOnly] is on (series
         * fields apply to every issue regardless); otherwise these are the ones worth remapping.
         */
        val unmatchedCount: Int
            get() = entries.count { !it.entry.skipped && it.entry.matchedVolume == null }

        /**
         * Included volumes with at least one locked field — the batch summary
         * (match-review-diff plan Stage 2). Matches
         * [MetadataWriteWorker][com.jpishimwe.yatta.data.scan.MetadataWriteWorker]'s own gating
         * exactly: a skipped volume is never in the write plan at all, locked or not, so counting it
         * here would claim credit a lock isn't actually earning.
         */
        val lockedCount: Int
            get() = entries.count { !it.entry.skipped && it.lockedFields.isNotEmpty() }

        /**
         * Derived rather than stored: [MetadataMatchEvent.SetSeriesOnlyForAll] keeps every entry's
         * `applySeriesOnly` in lockstep, so the batch control reads back off the entries themselves
         * and there is no second copy of the truth to drift.
         */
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

    /**
     * Series-info-only is a per-batch decision in practice, so it is one control, not 27. Storage
     * stays per-entry in [MatchEntry] — only the control is hoisted. The edition case already set
     * every entry at once (see [MetadataMatchViewModel.selectResult]), which is the existing evidence
     * that this was always batch-shaped; 27 identical checkboxes were 27 chances to write back an
     * inconsistent plan.
     */
    data class SetSeriesOnlyForAll(
        val enabled: Boolean,
    ) : MetadataMatchEvent

    data class RemapVolume(
        val comicId: Long,
        val volume: String?,
    ) : MetadataMatchEvent

    /** Opens [MetadataMatchUiState.Review.openDiff] for one volume — the opt-in file-IO tier
     * (match-review-diff plan Stage 3). */
    data class OpenDiff(
        val comicId: Long,
    ) : MetadataMatchEvent

    data object CloseDiff : MetadataMatchEvent

    data object ConfirmWriteBack : MetadataMatchEvent
}
