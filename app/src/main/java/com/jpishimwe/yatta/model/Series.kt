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
    /** How many volumes are marked completed — already computed by `SeriesWithStats`'s own
     * aggregate query to derive [readingStatus]; exposed here too so the cover-actions sheet header
     * can say "4 read" instead of restating the [readingStatus] pill (polish-18 task 19). */
    val completedCount: Int = 0,
)

enum class ReadingStatus { Unread, InProgress, Read }
