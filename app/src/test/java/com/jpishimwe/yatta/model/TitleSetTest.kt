package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TitleSetTest {
    @Test
    fun `preferred returns correct language according to preference`() {
        val titles =
            TitleSet(
                canonical = "Shingeki no Kyojin",
                all =
                    listOf(
                        LocalizedTitle("ja-ro", "Shingeki no Kyojin"),
                        LocalizedTitle("en", "Attack on Titan"),
                        LocalizedTitle("ja", "進撃の巨人"),
                    ),
            )

        assertEquals("Attack on Titan", titles.preferred(TitleLanguage.English))
        assertEquals("Shingeki no Kyojin", titles.preferred(TitleLanguage.Romaji))
        assertEquals("進撃の巨人", titles.preferred(TitleLanguage.Native))
    }

    @Test
    fun `preferred falls back gracefully when requested language missing`() {
        val titles =
            TitleSet(
                canonical = "Attack on Titan",
                all = listOf(LocalizedTitle("en", "Attack on Titan")),
            )

        assertEquals("Attack on Titan", titles.preferred(TitleLanguage.Romaji))
        assertEquals("Attack on Titan", titles.preferred(TitleLanguage.Native))
    }
}
