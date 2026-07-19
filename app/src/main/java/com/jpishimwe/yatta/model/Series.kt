package com.jpishimwe.yatta.model

data class Series(
    val id: Long,
    val libraryId: Long,
    val name: String,
    val coverThumbPath: String?,
    val readingDirection: ReadingDirection?,
    val comicCount: Int,
    val readingStatus: ReadingStatus,
    /** Fetched via metadata-fetch (MangaDex); null until a match has been written back. */
    val summary: String? = null,
    val status: String? = null,
    /** Whether a MangaDex match has ever been confirmed for this series (match-review-diff plan
     * Stage 4) — `series.fetched_json IS NOT NULL`. No timestamp, only ever/never. */
    val matched: Boolean = false,
)

enum class ReadingStatus { Unread, InProgress, Read }
