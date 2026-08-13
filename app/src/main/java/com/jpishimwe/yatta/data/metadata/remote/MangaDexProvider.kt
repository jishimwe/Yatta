package com.jpishimwe.yatta.data.metadata.remote

import com.jpishimwe.yatta.data.metadata.MetadataProvider
import com.jpishimwe.yatta.data.metadata.remote.dto.MangaAttributesDto
import com.jpishimwe.yatta.data.metadata.remote.dto.MangaDto
import com.jpishimwe.yatta.model.AggregateVolume
import com.jpishimwe.yatta.model.LocalizedTitle
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesAggregate
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.model.TitleSet
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG_GROUP_GENRE = "genre"

/**
 * Trims a value MangaDex returns verbatim, and treats a now-empty one as absent.
 *
 * Its strings are human-entered and arrive with their padding intact — `"Ookubo Atsushi "` is a real
 * author name from the live API, and it was reaching users' `ComicInfo.xml` with the trailing space
 * still on it (#45). This boundary is the only place that should have to know: everything downstream
 * compares these values (`comics.writer` and the `comics_fts` index in 5c-A most of all), and
 * `"Ookubo Atsushi "` and `"Ookubo Atsushi"` are different strings to all of it.
 */
private fun String?.tidy(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

private fun MangaAttributesDto.toTitleSet(): TitleSet {
    val canonical = title.values.firstNotNullOfOrNull { it.tidy() } ?: ""
    val allTitles = mutableListOf<LocalizedTitle>()

    fun collect(
        lang: String,
        value: String,
    ) {
        val cleaned = value.tidy() ?: return
        allTitles.add(LocalizedTitle(lang.trim(), cleaned))
    }
    title.forEach { (lang, value) -> collect(lang, value) }
    altTitles.forEach { altMap -> altMap.forEach { (lang, value) -> collect(lang, value) } }
    return TitleSet(canonical = canonical, all = allTitles)
}

/** Built client-side from the `cover_art` relationship — MangaDex serves no absolute cover URL. */
fun mangaDexCoverUrl(
    mangaId: String,
    fileName: String,
    sizePx: Int = 512,
): String = "https://uploads.mangadex.org/covers/$mangaId/$fileName.$sizePx.jpg"

/**
 * [MetadataProvider] backed by [MangaDexApi]. Maps the `data[]/relationships[]/attributes` envelope
 * onto the domain models the search UI and [com.jpishimwe.yatta.data.metadata.match.VolumeMatcher] use.
 */
@Singleton
class MangaDexProvider
    @Inject
    constructor(
        private val api: MangaDexApi,
    ) : MetadataProvider {
        override suspend fun search(
            query: String,
            titleLanguage: TitleLanguage,
        ): Result<List<SeriesMetadata>> =
            runCatching { api.search(title = query).data.map { it.toDomain(titleLanguage) } }

        override suspend fun aggregate(seriesId: String): Result<SeriesAggregate> =
            runCatching {
                val dto = api.aggregate(seriesId)
                SeriesAggregate(
                    volumes =
                        dto.volumes.values.map { v ->
                            AggregateVolume(
                                volume = v.volume,
                                chapterCount = v.chapters.size.takeIf { it > 0 } ?: v.count,
                                chapterNumbers = v.chapters.keys.toList(),
                            )
                        },
                )
            }

        private fun MangaDto.toDomain(titleLanguage: TitleLanguage): SeriesMetadata {
            val coverFileName =
                relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName
            val coverUrl = coverFileName?.let { mangaDexCoverUrl(id, it) }
            val author =
                relationships
                    .firstOrNull { it.type == "author" }
                    ?.attributes
                    ?.name
                    .tidy()
            val artist =
                relationships
                    .firstOrNull { it.type == "artist" }
                    ?.attributes
                    ?.name
                    .tidy()
            val genres =
                attributes.tags
                    .filter { it.attributes.group == TAG_GROUP_GENRE }
                    .mapNotNull { it.attributes.name["en"].tidy() }
            val titleSet = attributes.toTitleSet()
            val resolvedTitle =
                titleSet.preferred(
                    titleLanguage,
                    attributes.originalLanguage,
                )
            return SeriesMetadata(
                id = id,
                title = resolvedTitle,
                coverUrl = coverUrl,
                year = attributes.year,
                author = author,
                artist = artist,
                status = attributes.status.tidy(),
                demographic = attributes.publicationDemographic.tidy(),
                summary =
                    attributes.description["en"].tidy()
                        ?: attributes.description.values.firstNotNullOfOrNull { it.tidy() },
                genres = genres,
                readingDirection =
                    if (attributes.originalLanguage == "ja") {
                        ReadingDirection.Rtl
                    } else {
                        ReadingDirection.Ltr
                    },
                titles = titleSet,
                originalLanguage = attributes.originalLanguage,
            )
        }
    }
