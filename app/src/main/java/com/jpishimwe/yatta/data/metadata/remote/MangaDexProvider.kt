package com.jpishimwe.yatta.data.metadata.remote

import com.jpishimwe.yatta.data.metadata.MetadataProvider
import com.jpishimwe.yatta.data.metadata.remote.dto.MangaAttributesDto
import com.jpishimwe.yatta.data.metadata.remote.dto.MangaDto
import com.jpishimwe.yatta.model.AggregateVolume
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesAggregate
import com.jpishimwe.yatta.model.SeriesMetadata
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG_GROUP_GENRE = "genre"

/**
 * Picks the title a user is most likely to recognize. MangaDex's canonical `title` is the
 * original-language romanization (e.g. "Shingeki no Kyojin"); the English title ("Attack on Titan")
 * usually lives in `altTitles`. Prefer an explicit English title, then the canonical romanization,
 * then anything at all — so results are identifiable instead of showing romaji or foreign script.
 */
private fun MangaAttributesDto.bestDisplayTitle(): String =
    title["en"]
        ?: altTitles.firstNotNullOfOrNull { it["en"] }
        ?: title["ja-ro"]
        ?: title.values.firstOrNull()
        ?: ""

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
        override suspend fun search(query: String): Result<List<SeriesMetadata>> =
            runCatching { api.search(title = query).data.map { it.toDomain() } }

        override suspend fun aggregate(seriesId: String): Result<SeriesAggregate> =
            runCatching {
                val dto = api.aggregate(seriesId)
                SeriesAggregate(
                    volumes =
                        dto.volumes.values.map { v ->
                            AggregateVolume(
                                volume = v.volume,
                                chapterCount = v.chapters.size.takeIf { it > 0 } ?: v.count,
                            )
                        },
                )
            }

        private fun MangaDto.toDomain(): SeriesMetadata {
            val coverFileName =
                relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName
            val coverUrl = coverFileName?.let { mangaDexCoverUrl(id, it) }
            val author = relationships.firstOrNull { it.type == "author" }?.attributes?.name
            val artist = relationships.firstOrNull { it.type == "artist" }?.attributes?.name
            val genres =
                attributes.tags
                    .filter { it.attributes.group == TAG_GROUP_GENRE }
                    .mapNotNull { it.attributes.name["en"] }
            return SeriesMetadata(
                id = id,
                title = attributes.bestDisplayTitle(),
                coverUrl = coverUrl,
                year = attributes.year,
                author = author,
                artist = artist,
                status = attributes.status,
                demographic = attributes.publicationDemographic,
                summary =
                    attributes.description["en"] ?: attributes.description.values.firstOrNull(),
                genres = genres,
                // MangaDex has no explicit reading-direction field; Japanese-original manga is RTL,
                // everything else (manhwa/manhua, usually LTR or vertical) defaults to LTR.
                readingDirection =
                    if (attributes.originalLanguage ==
                        "ja"
                    ) {
                        ReadingDirection.Rtl
                    } else {
                        ReadingDirection.Ltr
                    },
            )
        }
    }
