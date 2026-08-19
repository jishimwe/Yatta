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
    /** Manual-edit mirrors of `ComicInfo.xml` fields the comic sheet's form models (#61) — see
     * [com.jpishimwe.yatta.data.local.ComicEntity] for why [metadataYear]/[metadataReadingDirection]
     * are distinct from [year] and from the reader's page-turn direction. */
    val volume: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val genre: String? = null,
    val publisher: String? = null,
    val metadataYear: Int? = null,
    val metadataReadingDirection: ReadingDirection? = null,
    /** True when Room is ahead of the file for these nine fields (a save's archive write was
     * withheld) — the comic sheet uses this to prefer Room over a stale file re-parse on reopen. */
    val metadataPendingWriteback: Boolean = false,
)
