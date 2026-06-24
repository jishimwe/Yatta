package com.jpishimwe.yatta.model

data class Series(
    val id: Long,
    val libraryId: Long,
    val name: String,
    val coverThumbPath: String?,
    val readingDirection: ReadingDirection?,
    val comicCount: Int,
    val readingStatus: ReadingStatus,
)

enum class ReadingStatus { Unread, InProgress, Read }
