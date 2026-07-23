package com.jpishimwe.yatta.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ComicFactsTest {
    private fun comic(
        format: String = "CBZ",
        pageCount: Int = 182,
        issueNumber: Float? = 3f,
    ) = Comic(
        id = 1L,
        seriesId = 1L,
        fileUri = "content://x/1",
        comicHash = "hash1",
        format = format,
        pageCount = pageCount,
        coverThumbPath = null,
        title = "Issue",
        seriesName = "Series",
        issueNumber = issueNumber,
        addedAt = 0L,
    )

    private fun progress(
        page: Int,
        completed: Boolean,
    ) = ReadProgress(
        comicHash = "hash1",
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        completed = completed,
        lastReadAt = 0L,
    )

    @Test
    fun `extracts format and page count unchanged`() {
        val facts = comicFacts(ComicWithProgress(comic(format = "PDF", pageCount = 40), null))

        assertEquals("PDF", facts.format)
        assertEquals(40, facts.pageCount)
    }

    @Test
    fun `volumeNumberText is null with no issue number`() {
        val facts = comicFacts(ComicWithProgress(comic(issueNumber = null), null))

        assertNull(facts.volumeNumberText)
    }

    @Test
    fun `volumeNumberText formats the issue number the same way ComicDisplayName does`() {
        val facts = comicFacts(ComicWithProgress(comic(issueNumber = 3f), null))

        assertEquals(ComicDisplayName.formatIssueNumber(3f), facts.volumeNumberText)
    }

    @Test
    fun `progressFraction is zero with no progress`() {
        val facts = comicFacts(ComicWithProgress(comic(pageCount = 100), null))

        assertEquals(0f, facts.progressFraction)
    }

    @Test
    fun `progressFraction mid-read reflects the current page`() {
        val cwp = ComicWithProgress(comic(pageCount = 100), progress(page = 40, completed = false))

        assertEquals(0.4f, comicFacts(cwp).progressFraction)
    }

    @Test
    fun `progressFraction is one once completed`() {
        val cwp = ComicWithProgress(comic(pageCount = 100), progress(page = 99, completed = true))

        assertEquals(1f, comicFacts(cwp).progressFraction)
    }
}
