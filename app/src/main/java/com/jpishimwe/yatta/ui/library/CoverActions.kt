package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series

/**
 * Actions available in a cover's long-press actions sheet — mirrors the reader's `PageAction`.
 *
 * Every member here **does something when tapped**. `Info` used to sit at the top of this list and
 * was not an action at all: it carried an empty `onClick`, existing only to hang the object's
 * details off. It now lives in `YattaActionSheet`'s header, where it reads as identity rather than
 * as a control that ignores you. `RemoveFromLibrary` is gone for the mirror-image reason — it was
 * permanently `enabled = false` with an empty `onClick` and a "(coming soon)" label, so it shipped a
 * promise instead of a feature. It returns with [[library-power-plan]]'s durable removal, as a row
 * that works.
 */
sealed interface CoverAction {
    data object MarkRead : CoverAction

    data object MarkUnread : CoverAction

    data object SetAsSeriesCover : CoverAction

    data object Convert : CoverAction

    data object EditMetadata : CoverAction

    /** Opens the "Find metadata" flow for this series (D2 in unified-modals-plan; never wired
     * until polish-18 task 16). */
    data object MatchMetadata : CoverAction

    /** Opens the reader on this series' next unread/in-progress volume — the same target
     * `LibraryViewModel.onSeriesRead` already resolves for the card's own primary action. */
    data object ReadNext : CoverAction

    data object OpenSeries : CoverAction

    data object RescanSeries : CoverAction
}

/** A [CoverAction] paired with its availability. */
data class CoverActionItem(
    val action: CoverAction,
    val enabled: Boolean,
)

/**
 * Ordered actions for a library series card. Pure: no side effects, no platform imports.
 * Mark-read/unread disable once the series is already fully in that state (a completed series
 * can't be marked read again; an untouched series has nothing to unmark). Match metadata/Read
 * next/Open series/Rescan (task 16–18) are always available — none of them depend on read state.
 */
fun seriesCoverActions(series: Series): List<CoverActionItem> =
    listOf(
        CoverActionItem(CoverAction.MarkRead, enabled = series.readingStatus != ReadingStatus.Read),
        CoverActionItem(
            CoverAction.MarkUnread,
            enabled = series.readingStatus != ReadingStatus.Unread,
        ),
        CoverActionItem(CoverAction.MatchMetadata, enabled = true),
        CoverActionItem(CoverAction.ReadNext, enabled = true),
        CoverActionItem(CoverAction.OpenSeries, enabled = true),
        CoverActionItem(CoverAction.RescanSeries, enabled = true),
    )

/**
 * Ordered actions for a series-detail volume card. [isConvertible] mirrors the on-disk-format
 * check that used to gate `ConvertibleCoverCard`'s overflow menu; [hasEditMetadata] is whether the
 * caller wired the manual editor at all (always true in production — polish-10 audit correction
 * 2). Convert only appears when convertible; the rest are always offered.
 */
fun comicCoverActions(
    cwp: ComicWithProgress,
    isConvertible: Boolean,
    hasEditMetadata: Boolean,
): List<CoverActionItem> =
    buildList {
        add(CoverActionItem(CoverAction.MarkRead, enabled = cwp.progress?.completed != true))
        add(CoverActionItem(CoverAction.MarkUnread, enabled = cwp.progress != null))
        add(CoverActionItem(CoverAction.SetAsSeriesCover, enabled = true))
        if (isConvertible) add(CoverActionItem(CoverAction.Convert, enabled = true))
        if (hasEditMetadata) add(CoverActionItem(CoverAction.EditMetadata, enabled = true))
    }
