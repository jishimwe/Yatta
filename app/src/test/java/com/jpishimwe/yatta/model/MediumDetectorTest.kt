package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MediumDetectorTest {
    @Test
    fun `detects Manga from Japanese original language`() {
        assertEquals(Medium.Manga, MediumDetector.detect(originalLanguage = "ja"))
    }

    @Test
    fun `detects BD from French original language`() {
        assertEquals(Medium.BD, MediumDetector.detect(originalLanguage = "fr"))
        assertEquals(Medium.BD, MediumDetector.detect(originalLanguage = "nl"))
    }

    @Test
    fun `detects Comic from English original language`() {
        assertEquals(Medium.Comic, MediumDetector.detect(originalLanguage = "en"))
    }

    @Test
    fun `detects Manga from RTL reading direction`() {
        assertEquals(Medium.Manga, MediumDetector.detect(readingDirection = ReadingDirection.Rtl))
    }

    @Test
    fun `detects BD from Tome unit word in filename`() {
        val parsed =
            ParsedComicName(series = "Asterix", number = 1.0f, numberKind = NumberKind.Tome)
        assertEquals(Medium.BD, MediumDetector.detect(parsedName = parsed))
    }
}
