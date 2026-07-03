package com.jpishimwe.yatta.data.metadata.match

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class EditionDetectorTest {
    @Test
    fun `plain series names are not editions`() {
        assertNull(EditionDetector.detect("Berserk"))
        assertNull(EditionDetector.detect("One Piece"))
        assertNull(EditionDetector.detect("Vinland Saga"))
    }

    @Test
    fun `cosmetic-only qualifiers are not treated as editions`() {
        // These change presentation, not volume count, so 1:1 volume matching is still valid.
        assertNull(EditionDetector.detect("Naruto Digital"))
        assertNull(EditionDetector.detect("Dragon Ball Full Color"))
        assertNull(EditionDetector.detect("Akira Remastered"))
    }

    @Test
    fun `omnibus-type editions are detected with their label`() {
        assertEquals("Deluxe Edition", EditionDetector.detect("Berserk Deluxe Edition"))
        assertEquals("Omnibus", EditionDetector.detect("Air Gear Omnibus"))
        assertEquals("Perfect Edition", EditionDetector.detect("Monster Perfect Edition"))
        assertEquals(
            "Complete Edition",
            EditionDetector.detect("Fullmetal Alchemist Complete Edition"),
        )
        assertEquals("Box Set", EditionDetector.detect("Death Note Box Set"))
    }

    @Test
    fun `N-in-1 omnibuses are detected`() {
        assertEquals("3-in-1", EditionDetector.detect("Naruto 3-in-1"))
        assertEquals("2 in 1", EditionDetector.detect("Bleach 2 in 1"))
    }

    @Test
    fun `japanese edition terms are detected`() {
        assertEquals("Kanzenban", EditionDetector.detect("Slam Dunk Kanzenban"))
        assertEquals("Bunko", EditionDetector.detect("Rurouni Kenshin Bunko"))
    }
}
