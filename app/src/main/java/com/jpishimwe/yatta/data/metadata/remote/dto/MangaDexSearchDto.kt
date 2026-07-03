package com.jpishimwe.yatta.data.metadata.remote.dto

import kotlinx.serialization.Serializable

/** `GET /manga` search envelope: `{ result, data: [...], limit, offset, total }`. */
@Serializable
data class MangaDexSearchResponseDto(
    val result: String = "ok",
    val data: List<MangaDto> = emptyList(),
)

@Serializable
data class MangaDto(
    val id: String,
    val attributes: MangaAttributesDto,
    val relationships: List<RelationshipDto> = emptyList(),
)

@Serializable
data class MangaAttributesDto(
    val title: Map<String, String> = emptyMap(),
    // MangaDex stores the canonical `title` in the original-language romanization (e.g.
    // `{"ja-ro":"Berserk"}`); the English title a user recognizes usually lives here, one
    // single-key map per alt title (e.g. `[{"en":"Attack on Titan"}, {"ja":"進撃の巨人"}, …]`).
    val altTitles: List<Map<String, String>> = emptyList(),
    val description: Map<String, String> = emptyMap(),
    val status: String? = null,
    val year: Int? = null,
    val publicationDemographic: String? = null,
    val originalLanguage: String? = null,
    val tags: List<TagDto> = emptyList(),
)

@Serializable
data class TagDto(
    val id: String,
    val attributes: TagAttributesDto,
)

@Serializable
data class TagAttributesDto(
    val name: Map<String, String> = emptyMap(),
    val group: String? = null,
)

/** A `relationships[]` entry — `cover_art` carries [RelationshipAttributesDto.fileName]; `author`/`artist` carry [RelationshipAttributesDto.name]. */
@Serializable
data class RelationshipDto(
    val id: String,
    val type: String,
    val attributes: RelationshipAttributesDto? = null,
)

@Serializable
data class RelationshipAttributesDto(
    val name: String? = null,
    val fileName: String? = null,
)
