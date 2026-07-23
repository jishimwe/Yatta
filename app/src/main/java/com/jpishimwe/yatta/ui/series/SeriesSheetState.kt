package com.jpishimwe.yatta.ui.series

import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata

/**
 * State for the series sheet (modal-grammar plan Stage 5) — the series' promotion to a real sheet
 * mirroring [com.jpishimwe.yatta.ui.comic.ComicSheetViewModel]'s shape, view mode only. Series-level
 * *edit* is out of scope here (Excluded, plan): its write path — the Room row alone, or every
 * volume's `ComicInfo.xml` via `MetadataWriteWorker` — is a data-layer decision worth its own plan.
 */
sealed interface SeriesSheetUiState {
    data object Loading : SeriesSheetUiState

    data object Error : SeriesSheetUiState

    data class Loaded(
        val series: Series,
        /** The series' fetched MangaDex result, decoded from `series.fetched_json` (task 18) —
         * null until a match has ever been confirmed. Holds author/artist/demographic/genres/year,
         * none of which [Series] itself carries (only its own summary/status/matched flag do). */
        val metadata: SeriesMetadata?,
    ) : SeriesSheetUiState
}

sealed interface SeriesSheetEvent {
    /** The primary "Read next" row — caller's navigation to own, like `ComicSheetEvent.Read`;
     * intercepted by [SeriesSheetContent] before it reaches [SeriesSheetViewModel] (the sheet's
     * one entry point, the library grid's long-press, already resolves the target itself via
     * `LibraryViewModel.onSeriesRead`/`selectReadTarget`). */
    data object ReadNext : SeriesSheetEvent

    /** Routes to this series' "Find metadata" flow — same caller-navigation shape as [ReadNext]. */
    data object MatchMetadata : SeriesSheetEvent

    /** Re-runs the load after [SeriesSheetUiState.Error] — a one-shot re-read, mirroring
     * `ComicSheetEvent.Retry`'s doc. */
    data object Retry : SeriesSheetEvent

    data object MarkRead : SeriesSheetEvent

    data object MarkUnread : SeriesSheetEvent

    data object RescanSeries : SeriesSheetEvent
}
