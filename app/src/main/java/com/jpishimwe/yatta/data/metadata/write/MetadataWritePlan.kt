package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.SeriesMetadata
import kotlinx.serialization.Serializable

/**
 * The confirmed match plan, handed off to [com.jpishimwe.yatta.data.scan.MetadataWriteWorker]
 * out-of-band via a temp JSON file in app cache (`MetadataWriteRepository`) rather than `WorkData`,
 * which is size-limited (Approach §5 of the metadata-fetch plan). Skipped entries are simply not
 * included — the worker only ever sees what it should write.
 */
@Serializable
data class MetadataWritePlan(
    val seriesId: Long,
    val libraryId: Long,
    val series: SeriesMetadata,
    val items: List<MetadataWriteItem>,
)

@Serializable
data class MetadataWriteItem(
    val comicId: Long,
    val uri: String,
    val format: String,
    /** Whole-number volume key matched by `VolumeMatcher`, or a user remap; null if unmatched. */
    val matchedVolume: String? = null,
    val chapterCount: Int? = null,
    /** User chose "series info only" — Volume/Count are omitted even if [matchedVolume] is set. */
    val applySeriesOnly: Boolean = false,
)
