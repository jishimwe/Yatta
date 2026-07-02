package com.jpishimwe.yatta.data.metadata.remote.dto

import kotlinx.serialization.Serializable

/**
 * `GET /manga/{id}/aggregate` envelope: `{ result, volumes: { "1": {...}, "none": {...} } }`.
 * Keyed by volume number as a string, plus a `"none"` bucket for volume-less chapters.
 */
@Serializable
data class MangaDexAggregateResponseDto(
    val result: String = "ok",
    val volumes: Map<String, AggregateVolumeDto> = emptyMap(),
)

@Serializable
data class AggregateVolumeDto(
    val volume: String,
    val count: Int = 0,
    val chapters: Map<String, AggregateChapterDto> = emptyMap(),
)

@Serializable
data class AggregateChapterDto(
    val chapter: String,
    val id: String,
    val count: Int = 1,
)
