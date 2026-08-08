package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage

/**
 * Builds the `ComicInfo.xml` to write for one comic: the fetched series fields **overlaid onto what
 * the file already had**.
 *
 * `<Title>` is always `existing?.title` verbatim: it's a per-issue title, and MangaDex's series-level
 * data carries no per-volume equivalent to overlay it with (this is also why [MetadataField.Title]
 * is not among the fields gated by [MetadataWriteItem.lockedFields] below — a lock the field can
 * never actually diverge from would be a lie of its own kind).
 */
object MetadataApplier {
    fun buildComicMetadata(
        series: SeriesMetadata,
        item: MetadataWriteItem,
        existing: ComicMetadata? = null,
        titleLanguage: TitleLanguage = TitleLanguage.English,
    ): ComicMetadata {
        val locked = item.lockedFields
        val includeVolumeFields = !item.applySeriesOnly
        val volume = if (includeVolumeFields) item.matchedVolume?.toIntOrNull() else null
        // A chapter-matched file keeps its own chapter number as `Number`; a volume-matched file
        // (or series-only) mirrors the volume, same as before this field existed.
        val number = if (includeVolumeFields) (item.chapterNumber ?: volume?.toFloat()) else null
        val genre = series.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")

        val volumeLocked = MetadataField.Volume in locked
        val seriesLocked = MetadataField.Series in locked
        val summaryLocked = MetadataField.Summary in locked
        val writerLocked = MetadataField.Writer in locked
        val pencillerLocked = MetadataField.Penciller in locked
        val genreLocked = MetadataField.Genre in locked
        val yearLocked = MetadataField.Year in locked

        val resolvedSeriesTitle =
            series.titles?.preferred(titleLanguage, series.originalLanguage) ?: series.title

        return ComicMetadata(
            pageCount = 0,
            series = if (seriesLocked) existing?.series else resolvedSeriesTitle,
            issueNumber =
                if (volumeLocked) {
                    existing?.issueNumber
                } else {
                    number ?: existing?.issueNumber
                },
            volume = if (volumeLocked) existing?.volume else volume ?: existing?.volume,
            count =
                if (volumeLocked) {
                    existing?.count
                } else {
                    (if (includeVolumeFields) item.chapterCount else null) ?: existing?.count
                },
            summary = if (summaryLocked) existing?.summary else series.summary ?: existing?.summary,
            writer = if (writerLocked) existing?.writer else series.author ?: existing?.writer,
            penciller =
                if (pencillerLocked) {
                    existing?.penciller
                } else {
                    series.artist ?: existing?.penciller
                },
            genre = if (genreLocked) existing?.genre else genre ?: existing?.genre,
            web = "https://mangadex.org/title/${series.id}",
            year = if (yearLocked) existing?.year else series.year ?: existing?.year,
            readingDirection = series.readingDirection ?: existing?.readingDirection,
            title = existing?.title,
            publisher = existing?.publisher,
            ageRating = existing?.ageRating,
            languageIso = existing?.languageIso,
        )
    }
}
