package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.SeriesMetadata

/**
 * Builds the [ComicMetadata] to write for one comic: series-level fields (Series, Author/Artist,
 * Summary, Genre, Web, Year, reading direction) always apply; Volume/Count only apply when matched
 * and the user hasn't chosen "series info only" (Approach §3 of the metadata-fetch plan — MangaDex's
 * aggregate is volume/chapter *structure*, not a per-volume synopsis source).
 */
object MetadataApplier {
    fun buildComicMetadata(
        series: SeriesMetadata,
        item: MetadataWriteItem,
    ): ComicMetadata {
        val includeVolumeFields = !item.applySeriesOnly
        val volume = if (includeVolumeFields) item.matchedVolume?.toIntOrNull() else null
        return ComicMetadata(
            pageCount = 0,
            series = series.title,
            // Write Number too (not just Volume): the worker sets Room's issue_number to the
            // matched volume, so ComicInfo must carry the same value or the next scan — which reads
            // Number, not Volume, for the issue — reverts it to the filename-parsed number.
            issueNumber = volume?.toFloat(),
            volume = volume,
            count = if (includeVolumeFields) item.chapterCount else null,
            summary = series.summary,
            writer = series.author,
            penciller = series.artist,
            genre = series.genres.takeIf { it.isNotEmpty() }?.joinToString(", "),
            web = "https://mangadex.org/title/${series.id}",
            year = series.year,
            readingDirection = series.readingDirection,
        )
    }
}
