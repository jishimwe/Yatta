package com.jpishimwe.yatta.data.metadata.remote

import com.jpishimwe.yatta.data.metadata.remote.dto.MangaDexAggregateResponseDto
import com.jpishimwe.yatta.data.metadata.remote.dto.MangaDexSearchResponseDto
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.TitleLanguage
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Captured (trimmed) real MangaDex response shapes — see Approach §1 of the metadata-fetch plan. */
private val SEARCH_JSON =
    """
    {
      "result": "ok",
      "data": [
        {
          "id": "a96676e5-8ae2-425e-b549-7f15dd34a6d8",
          "type": "manga",
          "attributes": {
            "title": { "en": "Monster" },
            "description": { "en": "A gripping thriller." },
            "status": "completed",
            "year": 1994,
            "publicationDemographic": "seinen",
            "originalLanguage": "ja",
            "tags": [
              {
                "id": "tag-1",
                "type": "tag",
                "attributes": { "name": { "en": "Psychological" }, "group": "genre" }
              },
              {
                "id": "tag-2",
                "type": "tag",
                "attributes": { "name": { "en": "Award Winning" }, "group": "format" }
              }
            ]
          },
          "relationships": [
            { "id": "cov-1", "type": "cover_art", "attributes": { "fileName": "cover.jpg" } },
            { "id": "auth-1", "type": "author", "attributes": { "name": "Naoki Urasawa" } },
            { "id": "art-1", "type": "artist", "attributes": { "name": "Naoki Urasawa" } }
          ]
        }
      ],
      "limit": 10,
      "offset": 0,
      "total": 1
    }
    """.trimIndent()

private val AGGREGATE_JSON =
    """
    {
      "result": "ok",
      "volumes": {
        "1": { "volume": "1", "count": 8, "chapters": { "1": { "chapter": "1", "id": "c1", "count": 1 } } },
        "none": { "volume": "none", "count": 2, "chapters": { "1000": { "chapter": "1000", "id": "c2", "count": 1 } } }
      }
    }
    """.trimIndent()

class MangaDexProviderTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `search deserializes and maps to domain`() =
        runTest {
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), SEARCH_JSON)
            val provider = MangaDexProvider(api)

            val results = provider.search("Monster").getOrThrow()

            assertEquals(1, results.size)
            val result = results.first()
            assertEquals("a96676e5-8ae2-425e-b549-7f15dd34a6d8", result.id)
            assertEquals("Monster", result.title)
            assertEquals(1994, result.year)
            assertEquals("Naoki Urasawa", result.author)
            assertEquals("Naoki Urasawa", result.artist)
            assertEquals("completed", result.status)
            assertEquals("seinen", result.demographic)
            assertEquals("A gripping thriller.", result.summary)
            assertEquals(listOf("Psychological"), result.genres)
            assertEquals(ReadingDirection.Rtl, result.readingDirection)
            assertEquals(
                "https://uploads.mangadex.org/covers/a96676e5-8ae2-425e-b549-7f15dd34a6d8/cover.jpg.512.jpg",
                result.coverUrl,
            )
        }

    @Test
    fun `English title is taken from altTitles when the canonical title is romanized`() =
        runTest {
            // Real MangaDex shape: canonical title is the ja-ro romanization, the English title the
            // user recognizes lives in altTitles.
            val altTitleJson =
                SEARCH_JSON
                    .replace(
                        "\"title\": { \"en\": \"Monster\" }",
                        "\"title\": { \"ja-ro\": \"Kaibutsu\" }",
                    ).replace(
                        "\"description\": { \"en\": \"A gripping thriller.\" }",
                        "\"altTitles\": [ { \"ja\": \"MONSTER\" }, { \"en\": \"Monster\" } ]," +
                            "\"description\": { \"en\": \"A gripping thriller.\" }",
                    )
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), altTitleJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster").getOrThrow().first()
            assertEquals("Monster", result.title)
        }

    /** A1/D1: the same altTitles shape, but the caller asks for the romanization instead. */
    @Test
    fun `Romaji title language prefers the ja-ro title over the English alt title`() =
        runTest {
            val altTitleJson =
                SEARCH_JSON
                    .replace(
                        "\"title\": { \"en\": \"Monster\" }",
                        "\"title\": { \"ja-ro\": \"Kaibutsu\" }",
                    ).replace(
                        "\"description\": { \"en\": \"A gripping thriller.\" }",
                        "\"altTitles\": [ { \"ja\": \"MONSTER\" }, { \"en\": \"Monster\" } ]," +
                            "\"description\": { \"en\": \"A gripping thriller.\" }",
                    )
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), altTitleJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster", TitleLanguage.Romaji).getOrThrow().first()
            assertEquals("Kaibutsu", result.title)
        }

    /** A1/D1: same shape again, this time asking for the original-script title. */
    @Test
    fun `Native title language prefers the ja title over the romanization and English`() =
        runTest {
            val altTitleJson =
                SEARCH_JSON
                    .replace(
                        "\"title\": { \"en\": \"Monster\" }",
                        "\"title\": { \"ja-ro\": \"Kaibutsu\" }",
                    ).replace(
                        "\"description\": { \"en\": \"A gripping thriller.\" }",
                        "\"altTitles\": [ { \"ja\": \"MONSTER\" }, { \"en\": \"Monster\" } ]," +
                            "\"description\": { \"en\": \"A gripping thriller.\" }",
                    )
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), altTitleJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster", TitleLanguage.Native).getOrThrow().first()
            assertEquals("MONSTER", result.title)
        }

    /** No language passed at all — the default must keep behaving exactly as before this wire-up. */
    @Test
    fun `default title language is English when the caller doesn't specify`() =
        runTest {
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), SEARCH_JSON)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster").getOrThrow().first()
            assertEquals("Monster", result.title)
        }

    @Test
    fun `manga with no cover_art relationship has null coverUrl`() =
        runTest {
            val noCoverJson = SEARCH_JSON.replace("\"cover_art\"", "\"cover_art_missing\"")
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), noCoverJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster").getOrThrow().first()
            assertNull(result.coverUrl)
        }

    @Test
    fun `non-Japanese original language defaults to LTR`() =
        runTest {
            val manhwaJson =
                SEARCH_JSON.replace(
                    "\"originalLanguage\": \"ja\"",
                    "\"originalLanguage\": \"ko\"",
                )
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), manhwaJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster").getOrThrow().first()
            assertEquals(ReadingDirection.Ltr, result.readingDirection)
        }

    @Test
    fun `aggregate maps volumes keyed by chapter count`() =
        runTest {
            val api = mockk<MangaDexApi>()
            coEvery { api.aggregate("id-1") } returns
                json.decodeFromString(MangaDexAggregateResponseDto.serializer(), AGGREGATE_JSON)
            val provider = MangaDexProvider(api)

            val aggregate = provider.aggregate("id-1").getOrThrow()

            assertEquals(2, aggregate.volumes.size)
            val volumeOne = aggregate.volumes.first { it.volume == "1" }
            assertEquals(1, volumeOne.chapterCount)
            assertEquals(listOf("1"), volumeOne.chapterNumbers)
            val none = aggregate.volumes.first { it.volume == "none" }
            assertEquals(1, none.chapterCount)
            assertEquals(listOf("1000"), none.chapterNumbers)
        }

    @Test
    fun `aggregate with no data deserializes MangaDex's empty-array volumes`() =
        runTest {
            // Confirmed live against api.mangadex.org: a manga with no aggregate data returns
            // "volumes":[] (a JSON array), not "volumes":{} — a bare Map<String,T> can't parse that.
            val emptyAggregateJson = """{"result":"ok","volumes":[]}"""
            val api = mockk<MangaDexApi>()
            coEvery { api.aggregate("id-empty") } returns
                json.decodeFromString(MangaDexAggregateResponseDto.serializer(), emptyAggregateJson)
            val provider = MangaDexProvider(api)

            val aggregate = provider.aggregate("id-empty").getOrThrow()

            assertEquals(0, aggregate.volumes.size)
            assertTrue(aggregate.volumes.all { it.chapterNumbers.isEmpty() })
        }

    @Test
    fun `search failure surfaces as Result failure`() =
        runTest {
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } throws RuntimeException("network down")
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster")
            assert(result.isFailure)
        }

    /**
     * #45: MangaDex returns human-entered strings with their padding intact — the live API really
     * does serve `"Ookubo Atsushi "` — and it was reaching users' `ComicInfo.xml` untouched. These
     * values are what `comics.writer` and the `comics_fts` index will compare on, where a trailing
     * space makes two identical names different strings.
     */
    @Test
    fun `padded remote strings are trimmed at the provider boundary`() =
        runTest {
            val paddedJson =
                SEARCH_JSON
                    .replace("\"name\": \"Naoki Urasawa\"", "\"name\": \"  Naoki Urasawa \"")
                    .replace(
                        "\"title\": { \"en\": \"Monster\" }",
                        "\"title\": { \"en\": \" Monster \" }",
                    ).replace(
                        "\"name\": { \"en\": \"Psychological\" }",
                        "\"name\": { \"en\": \"Psychological \" }",
                    ).replace(
                        "\"description\": { \"en\": \"A gripping thriller.\" }",
                        "\"description\": { \"en\": \" A gripping thriller. \" }",
                    ).replace("\"status\": \"completed\"", "\"status\": \" completed \"")
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), paddedJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster").getOrThrow().first()

            assertEquals("Naoki Urasawa", result.author)
            assertEquals("Naoki Urasawa", result.artist)
            assertEquals("Monster", result.title)
            assertEquals(listOf("Psychological"), result.genres)
            assertEquals("A gripping thriller.", result.summary)
            assertEquals("completed", result.status)
        }

    /** A value that is nothing but padding is absent, not an empty string. */
    @Test
    fun `whitespace-only remote strings become null rather than blank`() =
        runTest {
            val blankJson =
                SEARCH_JSON
                    .replace("\"name\": \"Naoki Urasawa\"", "\"name\": \"   \"")
                    .replace(
                        "\"description\": { \"en\": \"A gripping thriller.\" }",
                        "\"description\": { \"en\": \"  \" }",
                    )
            val api = mockk<MangaDexApi>()
            coEvery { api.search(title = "Monster") } returns
                json.decodeFromString(MangaDexSearchResponseDto.serializer(), blankJson)
            val provider = MangaDexProvider(api)

            val result = provider.search("Monster").getOrThrow().first()

            assertNull(result.author)
            assertNull(result.artist)
            assertNull(result.summary)
        }

    @Test
    fun `mangaDexCoverUrl builds the sized thumbnail URL`() {
        assertEquals(
            "https://uploads.mangadex.org/covers/abc/def.jpg.256.jpg",
            mangaDexCoverUrl("abc", "def.jpg", 256),
        )
        assertEquals(
            "https://uploads.mangadex.org/covers/abc/def.jpg.512.jpg",
            mangaDexCoverUrl("abc", "def.jpg"),
        )
    }
}
