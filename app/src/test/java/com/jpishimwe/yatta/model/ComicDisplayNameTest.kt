package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ComicDisplayNameTest {
    private fun createComic(
        title: String?,
        seriesName: String?,
        issueNumber: Float?,
        numberKind: NumberKind? = null,
        year: Int? = null,
    ): Comic =
        Comic(
            id = 1L,
            seriesId = 1L,
            fileUri = "file://some/path/comic.cbz",
            comicHash = "hash",
            format = "CBZ",
            pageCount = 100,
            coverThumbPath = null,
            title = title,
            seriesName = seriesName,
            issueNumber = issueNumber,
            addedAt = 123456789L,
            numberKind = numberKind,
            year = year,
        )

    @Test
    fun `title is present and is not a restatement`() {
        val comic = createComic("The Joker's Revenge", "Batman", 1f)
        assertEquals("The Joker's Revenge", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `title is restatement of series and issue`() {
        val comic = createComic("Batman #01", "Batman", 1f)
        assertEquals("Batman — Vol. 01", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `title is restatement of volume only`() {
        val comic = createComic("Vol. 01", "Batman", 1f)
        assertEquals("Batman — Vol. 01", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `no title but numbered`() {
        val comic = createComic(null, "Batman", 1f)
        assertEquals("Batman — Vol. 01", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `no title and unnumbered`() {
        val comic = createComic(null, "Batman", null)
        assertEquals("Batman", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `fractional issue number`() {
        val comic = createComic(null, "X-Men", 12.5f)
        assertEquals("X-Men — Vol. 12.5", ComicDisplayName.label(comic, "X-Men"))
    }

    @Test
    fun `fractional issue number zero padded`() {
        val comic = createComic(null, "X-Men", 5.5f)
        assertEquals("X-Men — Vol. 05.5", ComicDisplayName.label(comic, "X-Men"))
    }

    @Test
    fun `large issue number not padded`() {
        val comic = createComic(null, "Amazing Spider-Man", 123f)
        assertEquals(
            "Amazing Spider-Man — Vol. 123",
            ComicDisplayName.label(comic, "Amazing Spider-Man"),
        )
    }

    @Test
    fun `title contains series name and volume and distinct subtitle`() {
        val comic = createComic("Batman Vol. 1 - The Joker's Revenge", "Batman", 1f)
        assertEquals("Batman Vol. 1 - The Joker's Revenge", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `title is raw filename with extension`() {
        val comic = createComic("Batman #001.cbz", "Batman", 1f)
        assertEquals("Batman — Vol. 01", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `title is raw filename with extension and tag brackets`() {
        val comic = createComic("Vinland Saga Tome 27 (2023) [Digital].cbz", "Vinland Saga", 27f)
        assertEquals("Vinland Saga — Vol. 27", ComicDisplayName.label(comic, "Vinland Saga"))
    }

    @Test
    fun `title is distinct title with filename extension`() {
        val comic = createComic("Batman Vol. 1 - The Joker's Revenge.cbz", "Batman", 1f)
        assertEquals("Batman Vol. 1 - The Joker's Revenge", ComicDisplayName.label(comic, "Batman"))
    }

    @Test
    fun `title with bare fused chapter range and parenthesized volume is a restatement`() {
        val comic =
            createComic(
                "Claymore - c001-004 (v01) [Digital] [VIZ Media].cbz",
                "Claymore",
                1f,
            )
        assertEquals("Claymore — Vol. 01", ComicDisplayName.label(comic, "Claymore"))
    }

    @Test
    fun `title with bare omnibus qualifier outside tags is a restatement`() {
        val comic =
            createComic(
                "Air Gear Omnibus v01 (2016) (Digital) (3-in-1) (Shadowcat-Empire) (ED).cbz",
                "Air Gear",
                1f,
            )
        assertEquals("Air Gear — Vol. 01", ComicDisplayName.label(comic, "Air Gear"))
    }

    @Test
    fun `series name containing parenthetical content still matches the title prefix`() {
        // ComicNameParser only strips leading/trailing tag groups, so a mid-string qualifier like
        // "(The Perfect Edition)" stays folded into the parsed series name. isRestatement used to
        // compare that raw (unstripped) series name against a title whose own parens had already
        // been stripped, so the prefix could never match and the whole raw filename leaked through.
        val comic =
            createComic(
                "20th Century Boys (The Perfect Edition) v01 (2018) (c2c) (Trite).cbr",
                "20th Century Boys (The Perfect Edition)",
                1f,
            )
        assertEquals(
            "20th Century Boys (The Perfect Edition) — Vol. 01",
            ComicDisplayName.label(comic, "20th Century Boys (The Perfect Edition)"),
        )
    }

    @Test
    fun `volume-kind comic with a populated year renders without a year suffix`() {
        // Regression guard for the audit-housekeeping year/edition backfill: before it,
        // `comic.year` was null for every row, so a Volume-kind comic always resolved to
        // `Medium.Manga` and printed no year. Backfilling `year` must not flip that — a populated
        // year on a Volume-kind comic must still render "Series — Vol. NN", never gain a
        // " (YYYY)" suffix (that only happens for `Medium.Unknown`/`Medium.Comic`).
        val comic =
            createComic(
                title = null,
                seriesName = "Naruto",
                issueNumber = 1f,
                numberKind = NumberKind.Volume,
                year = 2006,
            )
        assertEquals("Naruto — Vol. 01", ComicDisplayName.label(comic, "Naruto"))
    }
}
