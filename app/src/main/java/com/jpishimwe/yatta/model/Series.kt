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
)

enum class ReadingStatus { Unread, InProgress, Read }
