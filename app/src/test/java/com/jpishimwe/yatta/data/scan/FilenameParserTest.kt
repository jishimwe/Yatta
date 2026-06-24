package com.jpishimwe.yatta.data.scan

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class FilenameParserTest {
    private val parser = FilenameParser()

    private fun parse(filename: String) = parser.parse(filename)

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
