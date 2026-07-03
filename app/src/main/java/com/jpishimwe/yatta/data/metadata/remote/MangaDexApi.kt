package com.jpishimwe.yatta.data.metadata.remote

import com.jpishimwe.yatta.data.metadata.remote.dto.MangaDexAggregateResponseDto
import com.jpishimwe.yatta.data.metadata.remote.dto.MangaDexSearchResponseDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * `https://api.mangadex.org` — no API key, public REST. No `contentRating[]` param is sent: the API
 * default already excludes `pornographic` (returns `safe` + `suggestive` + `erotica`).
 */
interface MangaDexApi {
    @GET("manga")
    suspend fun search(
        @Query("title") title: String,
        @Query("limit") limit: Int = 10,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist"),
        // Without an explicit order, MangaDex sorts by *latest chapter uploaded* — so the actual
        // title match is buried among unrelated series with recent uploads. Relevance-ranking the
        // title query is what puts the real match first.
        @Query("order[relevance]") orderRelevance: String = "desc",
    ): MangaDexSearchResponseDto

    @GET("manga/{id}/aggregate")
    suspend fun aggregate(
        @Path("id") id: String,
    ): MangaDexAggregateResponseDto
}
