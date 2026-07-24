package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.MetadataField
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
    /**
     * The local chapter number, set only when `VolumeMatcher` matched via the chapter index
     * (`MatchEntry.matchedByChapter`). When present, write-back keeps this as `Number` instead of
     * overwriting it with [matchedVolume] — a chapter file's issue number must survive even though
     * its `Volume` is now known.
     */
    val chapterNumber: Float? = null,
    /** User chose "series info only" — Volume/Count are omitted even if [matchedVolume] is set. */
    val applySeriesOnly: Boolean = false,
    /**
     * The comic's locked fields (D3/D5) — shielded from this write's overlay. Always empty as
     * serialized into the plan JSON; [com.jpishimwe.yatta.data.scan.MetadataWriteWorker] populates
     * it fresh from Room right before applying, so a lock toggled after the plan was built (but
     * before the worker runs) still takes effect.
     */
    val lockedFields: Set<MetadataField> = emptySet(),
)
