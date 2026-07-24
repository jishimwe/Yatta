package com.jpishimwe.yatta.data.metadata

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TextNormalizerTest {
    @Test
    fun `fold strips diacritics and converts full width`() {
        assertEquals("okami", TextNormalizer.fold("Ōkami"))
        assertEquals("attack", TextNormalizer.fold("Ａｔｔａｃｋ"))
        assertEquals("jojo s bizarre adventure", TextNormalizer.fold("JoJo's Bizarre Adventure!"))
        assertEquals("berserk and manga", TextNormalizer.fold("Berserk & Manga"))
    }

    @Test
    fun `fold handles empty and whitespace strings`() {
        assertEquals("", TextNormalizer.fold(""))
        assertEquals("", TextNormalizer.fold("   "))
    }
}
