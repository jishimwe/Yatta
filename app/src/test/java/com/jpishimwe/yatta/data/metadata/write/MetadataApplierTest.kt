package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MetadataApplierTest {
    private val series =
        SeriesMetadata(
            id = "manga-1",
            title = "Monster",
            coverUrl = null,
            year = 1994,
            author = "Naoki Urasawa",
            artist = "Naoki Urasawa",
            status = "completed",
            demographic = "seinen",
            summary = "A gripping thriller.",
            genres = listOf("Psychological", "Thriller"),
            readingDirection = ReadingDirection.Rtl,
        )

    @Test
    fun `matched entry includes volume and count`() {
        val item =
            MetadataWriteItem(
                comicId = 1,
                uri = "x",
                format = "CBZ",
                matchedVolume = "5",
                chapterCount = 8,
            )
        val metadata = MetadataApplier.buildComicMetadata(series, item)

        assertEquals("Monster", metadata.series)
        assertEquals(5, metadata.volume)
        // Number mirrors the matched volume so it survives a re-scan (which reads Number as issue).
        assertEquals(5f, metadata.issueNumber)
        assertEquals(8, metadata.count)
        assertEquals("Naoki Urasawa", metadata.writer)
        assertEquals("Naoki Urasawa", metadata.penciller)
        assertEquals("A gripping thriller.", metadata.summary)
        assertEquals("Psychological, Thriller", metadata.genre)
        assertEquals("https://mangadex.org/title/manga-1", metadata.web)
        assertEquals(1994, metadata.year)
        assertEquals(ReadingDirection.Rtl, metadata.readingDirection)
    }

    @Test
    fun `applySeriesOnly omits volume and count even if matched`() {
        val item =
            MetadataWriteItem(
                comicId = 1,
                uri = "x",
                format = "CBZ",
                matchedVolume = "5",
                chapterCount = 8,
                applySeriesOnly = true,
            )
        val metadata = MetadataApplier.buildComicMetadata(series, item)

        assertNull(metadata.volume)
        assertNull(metadata.issueNumber)
        assertNull(metadata.count)
        assertEquals("Monster", metadata.series)
    }

    @Test
    fun `unmatched entry has null volume and count`() {
        val item = MetadataWriteItem(comicId = 1, uri = "x", format = "CBZ")
        val metadata = MetadataApplier.buildComicMetadata(series, item)

        assertNull(metadata.volume)
        assertNull(metadata.count)
    }

    @Test
    fun `empty genres yields null genre string`() {
        val metadata =
            MetadataApplier.buildComicMetadata(
                series.copy(genres = emptyList()),
                MetadataWriteItem(1, "x", "CBZ"),
            )
        assertNull(metadata.genre)
    }
}
