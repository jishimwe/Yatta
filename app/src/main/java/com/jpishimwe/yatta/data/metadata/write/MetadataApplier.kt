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
        return ComicMetadata(
            pageCount = 0,
            series = series.title,
            volume = if (includeVolumeFields) item.matchedVolume?.toIntOrNull() else null,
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
