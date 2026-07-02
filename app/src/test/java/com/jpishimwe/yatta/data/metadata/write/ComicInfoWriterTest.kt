package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.data.scan.ComicInfoParser
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ReadingDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ComicInfoWriterTest {
    @Test
    fun `round-trip through the parser reproduces every field`() {
        val metadata =
            ComicMetadata(
                pageCount = 0,
                title = "Monster 01",
                readingDirection = ReadingDirection.Rtl,
                series = "Monster",
                issueNumber = 5.5f,
                volume = 5,
                summary = "A gripping thriller.",
                writer = "Naoki Urasawa",
                penciller = "Naoki Urasawa",
                genre = "Psychological, Thriller",
                count = 18,
                web = "https://mangadex.org/title/monster",
                publisher = "Viz Media",
                year = 1994,
                ageRating = "Mature",
                languageIso = "en",
            )

        val bytes = ComicInfoWriter.write(metadata)
        val parsed = ComicInfoParser.parse(bytes.inputStream())!!

        assertEquals(metadata.title, parsed.title)
        assertEquals(metadata.series, parsed.series)
        assertEquals(metadata.issueNumber, parsed.issueNumber)
        assertEquals(metadata.volume, parsed.volume)
        assertEquals(metadata.summary, parsed.summary)
        assertEquals(metadata.writer, parsed.writer)
        assertEquals(metadata.penciller, parsed.penciller)
        assertEquals(metadata.readingDirection, parsed.readingDirection)
        assertEquals(metadata.genre, parsed.genre)
        assertEquals(metadata.count, parsed.count)
        assertEquals(metadata.web, parsed.web)
        assertEquals(metadata.publisher, parsed.publisher)
        assertEquals(metadata.year, parsed.year)
        assertEquals(metadata.ageRating, parsed.ageRating)
        assertEquals(metadata.languageIso, parsed.languageIso)
    }

    @Test
    fun `Ltr direction round-trips as Ltr, not Rtl`() {
        val metadata = ComicMetadata(pageCount = 0, readingDirection = ReadingDirection.Ltr)
        val parsed = ComicInfoParser.parse(ComicInfoWriter.write(metadata).inputStream())!!
        assertEquals(ReadingDirection.Ltr, parsed.readingDirection)
    }

    @Test
    fun `null fields are omitted, not written as empty tags`() {
        val metadata = ComicMetadata(pageCount = 0, series = "Berserk")
        val parsed = ComicInfoParser.parse(ComicInfoWriter.write(metadata).inputStream())!!
        assertEquals("Berserk", parsed.series)
        assertNull(parsed.title)
        assertNull(parsed.readingDirection)
        assertNull(parsed.genre)
    }
}
