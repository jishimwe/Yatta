package com.jpishimwe.yatta.data.scan

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FilenameParserTest {
    private val parser = FilenameParser(ComicNameParser())

    private fun parse(filename: String) = parser.parse(filename)

    /**
     * The chapter-range-plus-volume shape — `FilenameParser`'s own KDoc cites this exact filename as
     * an example, but nothing tested it until a "1 of 27 volumes match" report put the parser under
     * suspicion. It was innocent: every volume parses correctly. Locked in across the whole run, not
     * just volume 1, because the bug being chased was specifically "only the first one works".
     */
    @Test
    fun `chapter range with volume in parens parses the volume, for every volume`() {
        val parsed =
            (1..27).map { v ->
                val start = (v - 1) * 4 + 1
                parse(
                    "Claymore - c%03d-%03d (v%02d) [Digital] [VIZ Media].cbz"
                        .format(start, start + 3, v),
                )
            }

        assertEquals(listOf("Claymore"), parsed.map { it.first }.distinct())
        assertEquals((1..27).map { it.toFloat() }, parsed.map { it.second })
    }

    @Test
    fun `standard series hash issue`() {
        val (series, issue) = parse("Batman #001.cbz")
        assertEquals("Batman", series)
        assertEquals(1f, issue)
    }

    @Test
    fun `volume and issue`() {
        val (series, issue) = parse("Amazing Spider-Man v1 #023.cbz")
        assertEquals("Amazing Spider-Man", series)
        assertEquals(23f, issue)
    }

    @Test
    fun `trailing year stripped`() {
        val (series, issue) = parse("Detective Comics 027 (1939).cbz")
        assertEquals("Detective Comics", series)
        assertEquals(27f, issue)
    }

    @Test
    fun `dash issue notation`() {
        val (series, issue) = parse("The Avengers - Issue 003.cbz")
        assertEquals("The Avengers", series)
        assertEquals(3f, issue)
    }

    @Test
    fun `float issue number`() {
        val (series, issue) = parse("X-Men #12.5.cbz")
        assertEquals("X-Men", series)
        assertEquals(12.5f, issue)
    }

    @Test
    fun `already clean name with no issue`() {
        val (series, issue) = parse("Standalone.cbz")
        assertEquals("Standalone", series)
        assertNull(issue)
    }

    @Test
    fun `empty after stripping returns original base`() {
        // pathological: all digits + year → fallback to original
        val (series, _) = parse("001 (2023).cbz")
        // should not be blank
        assertEquals(false, series.isBlank())
    }

    @Test
    fun `square bracket year stripped`() {
        val (series, issue) = parse("Batman 001 [2023].cbz")
        assertEquals("Batman", series)
        assertEquals(1f, issue)
    }
}
