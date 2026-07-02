package com.jpishimwe.yatta.model

/**
 * Comic metadata. Phase-1 fields are [pageCount], [title], and [readingDirection]. Phase-2 adds the
 * rich `ComicInfo.xml` fields. All new fields are nullable and additive — the [ComicSource] contract
 * is unchanged; sources that can't supply a field leave it null.
 */
data class ComicMetadata(
    val pageCount: Int,
    val title: String? = null,
    val readingDirection: ReadingDirection? = null,
    val series: String? = null,
    val issueNumber: Float? = null,
    val volume: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val genre: String? = null,
    val count: Int? = null,
    val web: String? = null,
    val publisher: String? = null,
    val year: Int? = null,
    val ageRating: String? = null,
    val languageIso: String? = null,
)
