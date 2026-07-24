package com.jpishimwe.yatta.model

import kotlinx.serialization.Serializable

/**
 * A fetched series-level metadata result from a [com.jpishimwe.yatta.data.metadata.MetadataProvider]
 * — shown in the search/disambiguation UI and, once confirmed, applied to every comic in the series.
 * `@Serializable` so it can ride inside a [com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan]
 * handed off to [com.jpishimwe.yatta.data.scan.MetadataWriteWorker] via a cache-file (WorkData is
 * size-limited).
 */
@Serializable
data class SeriesMetadata(
    val id: String,
    val title: String,
    val coverUrl: String?,
    val year: Int?,
    val author: String?,
    val artist: String?,
    val status: String?,
    val demographic: String?,
    val summary: String?,
    val genres: List<String> = emptyList(),
    val readingDirection: ReadingDirection? = null,
    val titles: TitleSet? = null,
    val originalLanguage: String? = null,
)
