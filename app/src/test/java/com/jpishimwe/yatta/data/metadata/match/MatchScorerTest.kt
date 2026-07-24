package com.jpishimwe.yatta.data.metadata.match

import com.jpishimwe.yatta.model.LocalizedTitle
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleSet
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MatchScorerTest {
    @Test
    fun `scores candidate against romaji alt titles`() {
        val series =
            SeriesMetadata(
                id = "1",
                title = "Attack on Titan",
                coverUrl = null,
                year = 2009,
                author = "Isayama Hajime",
                artist = null,
                status = null,
                demographic = null,
                summary = null,
                titles =
                    TitleSet(
                        canonical = "Shingeki no Kyojin",
                        all =
                            listOf(
                                LocalizedTitle("ja-ro", "Shingeki no Kyojin"),
                                LocalizedTitle("en", "Attack on Titan"),
                            ),
                    ),
            )

        val scored = MatchScorer.scoreCandidate("Shingeki no Kyojin", series)
        assertEquals(1.0f, scored.score, 0.01f)
        assertEquals(ConfidenceBucket.High, scored.confidence)
    }

    @Test
    fun `preselects best match when clearing margin and threshold`() {
        val candidate1 =
            SeriesMetadata(
                id = "101",
                title = "Absolute Batman",
                coverUrl = null,
                year = 2025,
                author = null,
                artist = null,
                status = null,
                demographic = null,
                summary = null,
                titles =
                    TitleSet(
                        "Absolute Batman",
                        listOf(LocalizedTitle("en", "Absolute Batman")),
                    ),
            )

        val candidate2 =
            SeriesMetadata(
                id = "102",
                title = "Batman Beyond",
                coverUrl = null,
                year = 1999,
                author = null,
                artist = null,
                status = null,
                demographic = null,
                summary = null,
                titles = TitleSet("Batman Beyond", listOf(LocalizedTitle("en", "Batman Beyond"))),
            )

        val (scored, preselectedId) =
            MatchScorer.scoreAndRank("Absolute Batman", listOf(candidate1, candidate2))

        assertEquals("101", preselectedId)
        assertTrue(scored.first().score >= 0.85f)
    }

    @Test
    fun `does not preselect when top score is ambiguous`() {
        val candidate1 =
            SeriesMetadata(
                id = "1",
                title = "Naruto",
                coverUrl = null,
                year = null,
                author = null,
                artist = null,
                status = null,
                demographic = null,
                summary = null,
                titles = TitleSet("Naruto", listOf(LocalizedTitle("en", "Naruto"))),
            )

        val candidate2 =
            SeriesMetadata(
                id = "2",
                title = "Naruto Shippuden",
                coverUrl = null,
                year = null,
                author = null,
                artist = null,
                status = null,
                demographic = null,
                summary = null,
                titles =
                    TitleSet(
                        "Naruto Shippuden",
                        listOf(LocalizedTitle("en", "Naruto Shippuden")),
                    ),
            )

        val (_, preselectedId) =
            MatchScorer.scoreAndRank("Naruto", listOf(candidate1, candidate2))

        assertNull(preselectedId)
    }
}
