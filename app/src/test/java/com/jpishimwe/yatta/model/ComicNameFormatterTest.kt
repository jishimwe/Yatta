package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ComicNameFormatterTest {
    @Test
    fun `formats manga volumes correctly`() {
        val parsed =
            ParsedComicName(series = "Naruto", number = 1.0f, numberKind = NumberKind.Volume)
        val result = ComicNameFormatter.canonical(parsed, Medium.Manga)
        assertEquals("Naruto Vol. 01", result)
    }

    @Test
    fun `formats Western single issue with year correctly`() {
        val parsed =
            ParsedComicName(
                series = "Absolute Batman",
                number = 11.0f,
                numberKind = NumberKind.Issue,
                year = 2025,
            )
        val result = ComicNameFormatter.canonical(parsed, Medium.Comic)
        assertEquals("Absolute Batman #011 (2025)", result)
    }

    @Test
    fun `formats Franco-Belgian tome correctly`() {
        val parsed =
            ParsedComicName(series = "Asterix", number = 5.0f, numberKind = NumberKind.Tome)
        val result = ComicNameFormatter.canonical(parsed, Medium.BD)
        assertEquals("Asterix Tome 05", result)
    }

    @Test
    fun `pads numbers beyond minDigits naturally`() {
        val parsed =
            ParsedComicName(series = "One Piece", number = 108.0f, numberKind = NumberKind.Volume)
        val result = ComicNameFormatter.canonical(parsed, Medium.Manga)
        assertEquals("One Piece Vol. 108", result)
    }
}
