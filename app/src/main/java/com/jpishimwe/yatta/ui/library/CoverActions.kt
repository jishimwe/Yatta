package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series

/** Actions available in a cover's long-press actions sheet — mirrors the reader's `PageAction`. */
sealed interface CoverAction {
    data object Info : CoverAction

    data object MarkRead : CoverAction

    data object MarkUnread : CoverAction

    data object SetAsSeriesCover : CoverAction

    data object Convert : CoverAction

    data object EditMetadata : CoverAction

    /** Always stubbed/disabled — forward seam for [[library-power-plan]]'s durable removal. */
    data object RemoveFromLibrary : CoverAction
}

/** A [CoverAction] paired with its availability. */
data class CoverActionItem(
    val action: CoverAction,
    val enabled: Boolean,
)

/**
 * Ordered actions for a library series card. Pure: no side effects, no platform imports.
 * Mark-read/unread disable once the series is already fully in that state (a completed series
 * can't be marked read again; an untouched series has nothing to unmark).
 */
fun seriesCoverActions(series: Series): List<CoverActionItem> =
    listOf(
        CoverActionItem(CoverAction.Info, enabled = true),
        CoverActionItem(CoverAction.MarkRead, enabled = series.readingStatus != ReadingStatus.Read),
        CoverActionItem(
            CoverAction.MarkUnread,
            enabled = series.readingStatus != ReadingStatus.Unread,
        ),
        CoverActionItem(CoverAction.RemoveFromLibrary, enabled = false),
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
        add(CoverActionItem(CoverAction.Info, enabled = true))
        add(CoverActionItem(CoverAction.MarkRead, enabled = cwp.progress?.completed != true))
        add(CoverActionItem(CoverAction.MarkUnread, enabled = cwp.progress != null))
        add(CoverActionItem(CoverAction.SetAsSeriesCover, enabled = true))
        if (isConvertible) add(CoverActionItem(CoverAction.Convert, enabled = true))
        if (hasEditMetadata) add(CoverActionItem(CoverAction.EditMetadata, enabled = true))
        add(CoverActionItem(CoverAction.RemoveFromLibrary, enabled = false))
    }
