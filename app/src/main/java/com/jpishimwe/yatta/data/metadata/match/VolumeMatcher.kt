package com.jpishimwe.yatta.data.metadata.match

import com.jpishimwe.yatta.model.AggregateVolume
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.SeriesAggregate
import kotlin.math.floor

/**
 * A best-effort, always-reviewed mapping from a series' local comics onto a fetched
 * [SeriesAggregate]. Never applied automatically — the match-review UI (Stage B) lets the user
 * remap, skip, or fall back to series-level-only fields for any entry before write-back (Stage C).
 */
data class MatchPlan(
    val entries: List<MatchEntry>,
    val isCountSane: Boolean = true,
    val localCount: Int = 0,
    val providerCount: Int = 0,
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
    val matchedByChapter: Boolean = false,
)

/**
 * Maps [Comic.issueNumber] (a fractional-capable `Float?`) onto [SeriesAggregate]'s string-keyed
 * volume buckets, routed by [Comic.numberKind]. Volume-kind numbers only ever consult the volume
 * tree (whole numbers only, `5.0f -> "5"`); chapter-kind numbers only ever consult the chapter
 * index (fractional keys like `10.5` allowed); everything else (`Issue`/`Part`/`Unknown`/`null`)
 * tries the volume tree first and falls back to the chapter index. The aggregate's `"none"`
 * bucket never contributes a match either way.
 */
object VolumeMatcher {
    fun match(
        comics: List<Comic>,
        aggregate: SeriesAggregate,
    ): MatchPlan {
        val volumesByKey = aggregate.volumes.associateBy { it.volume }
        val volumesByFloatKey =
            aggregate.volumes
                .mapNotNull { v ->
                    val f = v.volume.toFloatOrNull()
                    if (f != null) f to v else null
                }.toMap()

        // Exclude "none": a chapter known only in the volume-less bucket tells us no volume.
        // Sort ascending + putIfAbsent so a real, lower volume wins a duplicated chapter number
        // (group/language fragmentation can list the same chapter under several volumes).
        val chapterToVolume: Map<Float, AggregateVolume> =
            buildMap {
                aggregate.volumes
                    .filter { it.volume != "none" }
                    .sortedBy { it.volume.toFloatOrNull() ?: Float.MAX_VALUE }
                    .forEach { v ->
                        v.chapterNumbers.forEach { k ->
                            k.toFloatOrNull()?.let { putIfAbsent(it, v) }
                        }
                    }
            }

        fun volumeMatch(issue: Float?): AggregateVolume? =
            if (issue != null && issue.isFinite() && floor(issue) == issue) {
                volumesByKey[issue.toInt().toString()] ?: volumesByFloatKey[issue]
            } else {
                null
            }

        fun chapterMatch(issue: Float?): AggregateVolume? =
            if (issue != null && issue.isFinite()) chapterToVolume[issue] else null

        val entries =
            comics.map { comic ->
                val issue = comic.issueNumber
                var byChapter = false
                val volume =
                    when (comic.numberKind) {
                        NumberKind.Volume, NumberKind.Tome, NumberKind.Book -> volumeMatch(issue)
                        NumberKind.Chapter -> chapterMatch(issue)?.also { byChapter = true }
                        NumberKind.Issue, NumberKind.Part, NumberKind.Unknown, null ->
                            volumeMatch(issue) ?: chapterMatch(issue)?.also { byChapter = true }
                    }

                MatchEntry(
                    comicId = comic.id,
                    issueNumber = comic.issueNumber,
                    matchedVolume = volume?.volume,
                    chapterCount = volume?.chapterCount,
                    matchedByChapter = byChapter,
                )
            }

        val localWholeNumbers =
            comics
                .mapNotNull { it.issueNumber }
                .filter { floor(it) == it }
                .map { it.toInt() }
                .distinct()
                .sorted()

        val providerCount = aggregate.volumes.count { it.volume != "none" }
        val localCount = localWholeNumbers.size

        val isContiguous =
            localWholeNumbers.isNotEmpty() &&
                localWholeNumbers.first() == 1 &&
                localWholeNumbers.last() == localCount

        val isSane = isContiguous && (providerCount == 0 || localCount <= providerCount)

        return MatchPlan(
            entries = entries,
            isCountSane = isSane,
            localCount = localCount,
            providerCount = providerCount,
        )
    }
}
