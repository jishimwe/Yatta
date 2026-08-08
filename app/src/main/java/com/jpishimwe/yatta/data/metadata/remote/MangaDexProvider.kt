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

private fun MangaAttributesDto.toTitleSet(): TitleSet {
    val canonical = title.values.firstOrNull() ?: ""
    val allTitles = mutableListOf<LocalizedTitle>()
    title.forEach { (lang, value) ->
        allTitles.add(LocalizedTitle(lang, value))
    }
    altTitles.forEach { altMap ->
        altMap.forEach { (lang, value) ->
            allTitles.add(LocalizedTitle(lang, value))
        }
    }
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
            val author = relationships.firstOrNull { it.type == "author" }?.attributes?.name
            val artist = relationships.firstOrNull { it.type == "artist" }?.attributes?.name
            val genres =
                attributes.tags
                    .filter { it.attributes.group == TAG_GROUP_GENRE }
                    .mapNotNull { it.attributes.name["en"] }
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
                status = attributes.status,
                demographic = attributes.publicationDemographic,
                summary =
                    attributes.description["en"] ?: attributes.description.values.firstOrNull(),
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
