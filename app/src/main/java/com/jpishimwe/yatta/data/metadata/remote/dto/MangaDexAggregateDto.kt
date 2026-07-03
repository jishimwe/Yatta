package com.jpishimwe.yatta.data.metadata.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonTransformingSerializer

/**
 * `GET /manga/{id}/aggregate` envelope: `{ result, volumes: { "1": {...}, "none": {...} } }`.
 * Keyed by volume number as a string, plus a `"none"` bucket for volume-less chapters.
 *
 * MangaDex serializes an **empty** map as a JSON array (`[]`) instead of an empty object (`{}`) —
 * confirmed live against `api.mangadex.org` for a manga with no aggregate data. A bare
 * `Map<String, T>` can't deserialize a `[]`, so both `volumes` and `chapters` use a
 * [JsonTransformingSerializer] that treats any JSON array as an empty map.
 */
@Serializable
data class MangaDexAggregateResponseDto(
    val result: String = "ok",
    @Serializable(with = AggregateVolumeMapSerializer::class)
    val volumes: Map<String, AggregateVolumeDto> = emptyMap(),
)

@Serializable
data class AggregateVolumeDto(
    val volume: String,
    val count: Int = 0,
    @Serializable(with = AggregateChapterMapSerializer::class)
    val chapters: Map<String, AggregateChapterDto> = emptyMap(),
)

@Serializable
data class AggregateChapterDto(
    val chapter: String,
    val id: String,
    val count: Int = 1,
)

private fun emptyArrayToEmptyObject(element: JsonElement): JsonElement =
    if (element is JsonArray) JsonObject(emptyMap()) else element

private object AggregateVolumeMapSerializer :
    JsonTransformingSerializer<Map<String, AggregateVolumeDto>>(
        MapSerializer(String.serializer(), AggregateVolumeDto.serializer()),
    ) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        emptyArrayToEmptyObject(element)
}

private object AggregateChapterMapSerializer :
    JsonTransformingSerializer<Map<String, AggregateChapterDto>>(
        MapSerializer(String.serializer(), AggregateChapterDto.serializer()),
    ) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        emptyArrayToEmptyObject(element)
}
