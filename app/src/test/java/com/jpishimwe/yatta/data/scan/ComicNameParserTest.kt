package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.model.NumberKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ComicNameParserTest {
    private val parser = ComicNameParser()

    @Test
    fun `parses manga volume example correctly`() {
        val parsed = parser.parse("Naruto v01 (2003) (Digital) (AnHeroGold-Empire).cbz")
        assertEquals("Naruto", parsed.series)
        assertEquals(1.0f, parsed.number)
        assertEquals(NumberKind.Volume, parsed.numberKind)
        assertEquals(2003, parsed.year)
    }

    @Test
    fun `parses Western issue example correctly`() {
        val parsed = parser.parse("Absolute Batman 011 (2025) (Digital) (Shan-Empire).cbz")
        assertEquals("Absolute Batman", parsed.series)
        assertEquals(11.0f, parsed.number)
        assertEquals(NumberKind.Issue, parsed.numberKind)
        assertEquals(2025, parsed.year)
    }

    @Test
    fun `parses BD tome example correctly`() {
        val parsed = parser.parse("Vinland Saga Tome 27 (2023) [Digital].cbz")
        assertEquals("Vinland Saga", parsed.series)
        assertEquals(27.0f, parsed.number)
        assertEquals(NumberKind.Tome, parsed.numberKind)
        assertEquals(2023, parsed.year)
    }
}
