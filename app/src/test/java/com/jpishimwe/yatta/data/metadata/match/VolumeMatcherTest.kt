package com.jpishimwe.yatta.data.metadata.match

import com.jpishimwe.yatta.model.AggregateVolume
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.SeriesAggregate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class VolumeMatcherTest {
    private fun comic(
        id: Long,
        issueNumber: Float?,
    ) = Comic(
        id = id,
        seriesId = 1,
        fileUri = "content://x/$id",
        comicHash = "hash-$id",
        format = "CBZ",
        pageCount = 200,
        coverThumbPath = null,
        title = null,
        seriesName = "Monster",
        issueNumber = issueNumber,
        addedAt = 0,
    )

    private val aggregate =
        SeriesAggregate(
            volumes =
                listOf(
                    AggregateVolume("1", chapterCount = 8),
                    AggregateVolume("2", chapterCount = 7),
                    AggregateVolume("3", chapterCount = 6),
                    AggregateVolume("none", chapterCount = 2),
                ),
        )

    /**
     * The real Claymore case, and the reason this test exists: a user reported "only 1 of 27 volumes
     * match" and it was assumed to be a matcher bug. It is not.
     *
     * `api.mangadex.org/manga/be8fe64b-.../aggregate` returns **three** volume buckets — "27", "26",
     * "1" — and the English feed reports **6 chapters total**, because Claymore is licensed by VIZ and
     * MangaDex removes licensed chapters. The series page still has full metadata (title, author,
     * cover, summary), so search finds it and everything *looks* fine until the volumes don't line up.
     *
     * The matcher's job is to report that honestly, which it does: the three volumes MangaDex has are
     * matched, and the other 24 are unmatched because there is nothing to match them to. Locked in so
     * nobody "fixes" the matcher into inventing volumes the provider never had.
     */
    @Test
    fun `sparse provider data matches only what the provider actually has`() {
        val localVolumes = (1..27).map { comic(it.toLong(), it.toFloat()) }
        val licensedStrippedAggregate =
            SeriesAggregate(
                volumes =
                    listOf(
                        AggregateVolume("27", chapterCount = 6),
                        AggregateVolume("26", chapterCount = 1),
                        AggregateVolume("1", chapterCount = 1),
                    ),
            )

        val plan = VolumeMatcher.match(localVolumes, licensedStrippedAggregate)

        assertEquals(
            listOf("1", "26", "27"),
            plan.entries.mapNotNull { it.matchedVolume }.sorted(),
        )
        assertEquals(24, plan.entries.count { it.matchedVolume == null })
    }

    @Test
    fun `a complete aggregate matches every local volume`() {
        val localVolumes = (1..27).map { comic(it.toLong(), it.toFloat()) }
        val complete =
            SeriesAggregate(
                volumes = (1..27).map { AggregateVolume(it.toString(), chapterCount = 4) },
            )

        val plan = VolumeMatcher.match(localVolumes, complete)

        assertEquals(27, plan.entries.count { it.matchedVolume != null })
    }

    @Test
    fun `exact whole-number match`() {
        val plan = VolumeMatcher.match(listOf(comic(1, 1.0f)), aggregate)
        val entry = plan.entries.single()
        assertEquals("1", entry.matchedVolume)
        assertEquals(8, entry.chapterCount)
    }

    @Test
    fun `off-by-one gap is unmatched`() {
        val plan = VolumeMatcher.match(listOf(comic(1, 99.0f)), aggregate)
        val entry = plan.entries.single()
        assertNull(entry.matchedVolume)
        assertNull(entry.chapterCount)
    }

    @Test
    fun `fractional issue number is unmatched (could be a chapter count)`() {
        val plan = VolumeMatcher.match(listOf(comic(1, 5.5f)), aggregate)
        val entry = plan.entries.single()
        assertNull(entry.matchedVolume)
    }

    @Test
    fun `null issue number is unmatched`() {
        val plan = VolumeMatcher.match(listOf(comic(1, null)), aggregate)
        assertNull(plan.entries.single().matchedVolume)
    }

    @Test
    fun `never matches the none bucket`() {
        // No local comic's issue number is literally the string "none" — this documents the
        // invariant that volumeKeyFor can never produce "none".
        val plan = VolumeMatcher.match(listOf(comic(1, 0.0f)), aggregate)
        assertNull(plan.entries.single().matchedVolume)
    }

    @Test
    fun `omnibus-style gaps leave middle volumes matched and edges unmatched`() {
        val comics = listOf(comic(1, 1.0f), comic(2, 2.0f), comic(3, 3.0f), comic(4, 4.0f))
        val plan = VolumeMatcher.match(comics, aggregate)
        assertEquals(listOf("1", "2", "3", null), plan.entries.map { it.matchedVolume })
    }

    @Test
    fun `empty aggregate leaves everything unmatched`() {
        val plan = VolumeMatcher.match(listOf(comic(1, 1.0f)), SeriesAggregate(emptyList()))
        assertNull(plan.entries.single().matchedVolume)
    }
}
