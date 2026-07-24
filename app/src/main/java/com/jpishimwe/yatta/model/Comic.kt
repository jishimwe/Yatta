package com.jpishimwe.yatta.model

data class Comic(
    val id: Long,
    val seriesId: Long,
    val fileUri: String,
    val comicHash: String,
    val format: String,
    val pageCount: Int,
    val coverThumbPath: String?,
    val title: String?,
    val seriesName: String?,
    val issueNumber: Float?,
    val addedAt: Long,
    val numberKind: NumberKind? = null,
    val year: Int? = null,
    val edition: String? = null,
)
