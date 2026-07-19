package com.jpishimwe.yatta.domain.comic

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata

/**
 * The Room-resident half of a comic's detail — everything [ComicDetailLoader.observe] can produce
 * without opening the archive. Cheap enough to load for every row of a grid (match review, up to
 * dozens of volumes at once).
 */
data class ComicDetail(
    val cwp: ComicWithProgress,
    val seriesName: String?,
    val lockedFields: Set<MetadataField>,
    /** Per-field values from the series' last confirmed match — see [fetchedFieldValues]. */
    val fetchedValues: Map<MetadataField, String>,
)

/**
 * The file-IO half — an opt-in tier a caller has to explicitly ask for via
 * [ComicDetailLoader.loadFile], never bundled into [ComicDetail]. That boundary is what stops a
 * review grid from accidentally opening one archive per row.
 */
data class ComicFileDetail(
    val metadata: ComicMetadata?,
    val isConvertible: Boolean,
)

/**
 * Maps a series' last confirmed [SeriesMetadata] onto the [MetadataField]s
 * [com.jpishimwe.yatta.data.metadata.write.MetadataApplier] actually overlays from a fetch — the
 * same field set, so "diverges from fetched" means the same thing here as it does to that overlay.
 * Absent from the map = never fetched / provider had no opinion, matching [MetadataApplier]'s own
 * `series.x ?: existing?.x` fallback.
 */
fun fetchedFieldValues(series: SeriesMetadata?): Map<MetadataField, String> {
    if (series == null) return emptyMap()
    return buildMap {
        put(MetadataField.Series, series.title)
        series.summary?.let { put(MetadataField.Summary, it) }
        series.author?.let { put(MetadataField.Writer, it) }
        series.artist?.let { put(MetadataField.Penciller, it) }
        series.genres.takeIf { it.isNotEmpty() }?.let {
            put(
                MetadataField.Genre,
                it.joinToString(", "),
            )
        }
        series.year?.let { put(MetadataField.Year, it.toString()) }
    }
}
