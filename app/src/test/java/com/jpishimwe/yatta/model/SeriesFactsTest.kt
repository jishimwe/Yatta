package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SeriesFactsTest {
    private fun series(
        comicCount: Int = 12,
        completedCount: Int = 4,
        matched: Boolean = false,
        status: String? = null,
        readingDirection: ReadingDirection? = null,
    ) = Series(
        id = 1L,
        libraryId = 1L,
        name = "Berserk",
        coverThumbPath = null,
        readingDirection = readingDirection,
        comicCount = comicCount,
        readingStatus = ReadingStatus.InProgress,
        status = status,
        matched = matched,
        completedCount = completedCount,
    )

    @Test
    fun `extracts volume and completed counts unchanged`() {
        val facts = seriesFacts(series(comicCount = 12, completedCount = 4))

        assertEquals(12, facts.volumeCount)
        assertEquals(4, facts.completedCount)
    }

    @Test
    fun `matched is false for a never-matched series`() {
        val facts = seriesFacts(series(matched = false))

        assertFalse(facts.matched)
    }

    @Test
    fun `matched is true once a MangaDex match has been confirmed`() {
        val facts = seriesFacts(series(matched = true))

        assertTrue(facts.matched)
    }

    @Test
    fun `status passes through raw, unset is null`() {
        assertNull(seriesFacts(series(status = null)).status)
        assertEquals("ongoing", seriesFacts(series(status = "ongoing")).status)
    }

    @Test
    fun `direction passes through, unset is null`() {
        assertNull(seriesFacts(series(readingDirection = null)).direction)
        assertEquals(
            ReadingDirection.Rtl,
            seriesFacts(series(readingDirection = ReadingDirection.Rtl)).direction,
        )
        assertEquals(
            ReadingDirection.Ltr,
            seriesFacts(series(readingDirection = ReadingDirection.Ltr)).direction,
        )
    }
}
