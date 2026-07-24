package com.jpishimwe.yatta.model

/**
 * A provider's volume/chapter structure for one series — MangaDex's `/manga/{id}/aggregate` shape
 * generalized behind [com.jpishimwe.yatta.data.metadata.MetadataProvider]. This is volume→chapter
 * *structure*, not rich per-volume titles/summaries — [com.jpishimwe.yatta.data.metadata.match.VolumeMatcher]
 * uses it only to map a local issue number onto a volume number and chapter count.
 */
data class SeriesAggregate(
    val volumes: List<AggregateVolume>,
)

/**
 * One volume bucket. [volume] is the provider's raw key — a whole-number string ("1", "2", …) or
 * "none" for volume-less chapters. [chapterCount] is how many chapters fall under this volume.
 * [chapterNumbers] are the raw provider chapter keys under this volume (e.g. `["1", "2", "10.5"]`),
 * used by [com.jpishimwe.yatta.data.metadata.match.VolumeMatcher] to find a chapter's containing
 * volume — empty when the provider gave only a count with no chapter map.
 */
data class AggregateVolume(
    val volume: String,
    val chapterCount: Int,
    val chapterNumbers: List<String> = emptyList(),
)
