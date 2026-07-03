package com.jpishimwe.yatta.data.metadata

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SeriesQueryNormalizerTest {
    @Test
    fun `clean title passes through unchanged`() {
        assertEquals("Berserk", SeriesQueryNormalizer.normalize("Berserk"))
        assertEquals("Monster", SeriesQueryNormalizer.normalize("Monster"))
        assertEquals("One Piece", SeriesQueryNormalizer.normalize("One Piece"))
    }

    @Test
    fun `strips edition qualifiers`() {
        assertEquals("Berserk", SeriesQueryNormalizer.normalize("Berserk Deluxe Edition"))
        assertEquals("Monster", SeriesQueryNormalizer.normalize("Monster Perfect Edition"))
        assertEquals("Air Gear", SeriesQueryNormalizer.normalize("Air Gear Omnibus"))
        assertEquals(
            "Fullmetal Alchemist",
            SeriesQueryNormalizer.normalize("Fullmetal Alchemist Complete Edition"),
        )
    }

    @Test
    fun `strips format and language qualifiers`() {
        assertEquals("Dragon Ball", SeriesQueryNormalizer.normalize("Dragon Ball Full Color"))
        assertEquals("Naruto", SeriesQueryNormalizer.normalize("Naruto Digital"))
        assertEquals("Bleach", SeriesQueryNormalizer.normalize("Bleach Colored"))
    }

    @Test
    fun `strips leftover bracket and paren groups`() {
        assertEquals("Slam Dunk", SeriesQueryNormalizer.normalize("Slam Dunk (2016) [VIZ]"))
        assertEquals("Claymore", SeriesQueryNormalizer.normalize("Claymore [Digital]"))
    }

    @Test
    fun `strips trailing volume and issue tokens`() {
        assertEquals("Berserk", SeriesQueryNormalizer.normalize("Berserk v05"))
        assertEquals("Vinland Saga", SeriesQueryNormalizer.normalize("Vinland Saga Vol. 12"))
        assertEquals("Naruto", SeriesQueryNormalizer.normalize("Naruto 72"))
        assertEquals("One Punch Man", SeriesQueryNormalizer.normalize("One Punch Man #15"))
    }

    @Test
    fun `combines qualifier and volume stripping`() {
        assertEquals(
            "Berserk",
            SeriesQueryNormalizer.normalize("Berserk Deluxe Edition v03 (Digital)"),
        )
    }

    @Test
    fun `never returns blank - falls back to raw`() {
        // A name that is entirely qualifier tokens should not be erased to nothing.
        assertEquals("Omnibus", SeriesQueryNormalizer.normalize("Omnibus"))
    }

    @Test
    fun `preserves internal separators and trims dangling ones`() {
        assertEquals("Berserk", SeriesQueryNormalizer.normalize("Berserk - Deluxe Edition"))
        assertEquals(
            "JoJo's Bizarre Adventure",
            SeriesQueryNormalizer.normalize("JoJo's Bizarre Adventure"),
        )
    }
}
