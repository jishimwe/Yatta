package com.jpishimwe.yatta.data.metadata.match

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.SeriesAggregate
import kotlin.math.floor

/**
 * A best-effort, always-reviewed mapping from a series' local comics onto a fetched
 * [SeriesAggregate]. Never applied automatically — the match-review UI (Stage B) lets the user
 * remap, skip, or fall back to series-level-only fields for any entry before write-back (Stage C).
 */
data class MatchPlan(
    val entries: List<MatchEntry>,
)

/**
 * One comic's match state. [matchedVolume] / [chapterCount] are null when unmatched (fractional
 * issue number, or no aggregate volume with that key). [skipped] and [applySeriesOnly] are set by
 * the user in the review UI, never by [VolumeMatcher] itself.
 */
data class MatchEntry(
    val comicId: Long,
    val issueNumber: Float?,
    val matchedVolume: String? = null,
    val chapterCount: Int? = null,
    val skipped: Boolean = false,
    val applySeriesOnly: Boolean = false,
)

/**
 * Maps [Comic.issueNumber] (a fractional-capable `Float?`) onto [SeriesAggregate]'s string-keyed
 * volume buckets. Only whole-number issue numbers can match (`5.0f -> "5"`); fractional issues and
 * the aggregate's `"none"` bucket always fall out as unmatched, since a fractional local number
 * could be a chapter count rather than a volume — see the plan's Approach §3.
 */
object VolumeMatcher {
    fun match(
        comics: List<Comic>,
        aggregate: SeriesAggregate,
    ): MatchPlan {
        val volumesByKey = aggregate.volumes.associateBy { it.volume }
        val entries =
            comics.map { comic ->
                val volume = volumeKeyFor(comic.issueNumber)?.let { volumesByKey[it] }
                MatchEntry(
                    comicId = comic.id,
                    issueNumber = comic.issueNumber,
                    matchedVolume = volume?.volume,
                    chapterCount = volume?.chapterCount,
                )
            }
        return MatchPlan(entries)
    }

    private fun volumeKeyFor(issueNumber: Float?): String? {
        if (issueNumber == null || !issueNumber.isFinite()) return null
        if (floor(issueNumber) != issueNumber) return null
        return issueNumber.toInt().toString()
    }
}
