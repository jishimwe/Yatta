package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata

/**
 * Builds the `ComicInfo.xml` to write for one comic: the fetched series fields **overlaid onto what
 * the file already had**.
 *
 * ### Why [existing] is not optional in spirit
 *
 * [ComicInfoWriter] serializes exactly what it is handed and omits every null field, and
 * `CbzMetadataWriter` replaces the archive's `ComicInfo.xml` wholesale. So anything this function
 * leaves null is **deleted from the user's file**. Before the overlay, that meant every MangaDex
 * write-back silently destroyed `Title`, `Publisher`, `AgeRating` and `LanguageISO` — fields MangaDex
 * has no opinion about and this app never even modelled in its fetch path — plus `Number`/`Volume` on
 * any unmatched comic. Room survived that (its DAO coalesces), but the file did not.
 *
 * The rule is therefore: **a fetched value wins; otherwise the file keeps what it had.** The fetcher
 * only overwrites what it actually knows.
 *
 * ### What that fixes beyond the data loss
 *
 * "Series info only" now means what its label promises. Volume/Count are still not *applied* from the
 * provider, but the comic's own `Number`/`Volume` survive the write instead of being dropped and
 * silently re-derived from the filename on the next scan. Same for an unmatched comic: no volume to
 * write is a reason to leave the field alone, not a reason to erase it.
 *
 * Volume/Count only apply when matched and the user hasn't chosen "series info only" (Approach §3 of
 * the metadata-fetch plan — MangaDex's aggregate is volume/chapter *structure*, not a per-volume
 * synopsis source).
 *
 * [MetadataWriteItem.lockedFields] (D3/D5, unified-modals) extends the overlay rule: a **locked**
 * field always keeps [existing], exactly as if the fetcher had no opinion about it — locks intervene
 * here, not at the manual save (the sheet's own edit always writes what the user typed). `Volume`'s
 * lock also gates `issueNumber`/`count`: this applier already writes Number from Volume (see the
 * comment below) and derives Count from the same match, so locking Volume has to shield both or a
 * "locked" field would still visibly change on the next fetch.
 */
object MetadataApplier {
    fun buildComicMetadata(
        series: SeriesMetadata,
        item: MetadataWriteItem,
        existing: ComicMetadata? = null,
    ): ComicMetadata {
        val locked = item.lockedFields
        val includeVolumeFields = !item.applySeriesOnly
        val volume = if (includeVolumeFields) item.matchedVolume?.toIntOrNull() else null
        val genre = series.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")

        val volumeLocked = MetadataField.Volume in locked
        val seriesLocked = MetadataField.Series in locked
        val summaryLocked = MetadataField.Summary in locked
        val writerLocked = MetadataField.Writer in locked
        val pencillerLocked = MetadataField.Penciller in locked
        val genreLocked = MetadataField.Genre in locked
        val yearLocked = MetadataField.Year in locked

        return ComicMetadata(
            pageCount = 0,
            series = if (seriesLocked) existing?.series else series.title,
            // Write Number too (not just Volume): the worker sets Room's issue_number to the
            // matched volume, so ComicInfo must carry the same value or the next scan — which reads
            // Number, not Volume, for the issue — reverts it to the filename-parsed number.
            issueNumber =
                if (volumeLocked) {
                    existing?.issueNumber
                } else {
                    volume?.toFloat()
                        ?: existing?.issueNumber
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
                    series.artist
                        ?: existing?.penciller
                },
            genre = if (genreLocked) existing?.genre else genre ?: existing?.genre,
            web = "https://mangadex.org/title/${series.id}",
            year = if (yearLocked) existing?.year else series.year ?: existing?.year,
            readingDirection = series.readingDirection ?: existing?.readingDirection,
            // MangaDex is not a source for any of these, so the fetcher has no business touching
            // them. They exist here only to survive the rewrite.
            title = existing?.title,
            publisher = existing?.publisher,
            ageRating = existing?.ageRating,
            languageIso = existing?.languageIso,
        )
    }
}
