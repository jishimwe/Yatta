package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverActionsTest {
    private fun series(status: ReadingStatus) =
        Series(
            id = 1L,
            libraryId = 1L,
            name = "Berserk",
            coverThumbPath = null,
            readingDirection = null,
            comicCount = 6,
            readingStatus = status,
        )

    private fun comic() =
        Comic(
            id = 1L,
            seriesId = 1L,
            fileUri = "content://file/1",
            comicHash = "hash1",
            format = "CBZ",
            pageCount = 120,
            coverThumbPath = null,
            title = "Issue 1",
            seriesName = "Berserk",
            issueNumber = 1f,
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

    private fun itemFor(
        items: List<CoverActionItem>,
        action: CoverAction,
    ) = items.first { it.action == action }

    @Test
    fun `series actions are Info MarkRead MarkUnread RemoveFromLibrary in order`() {
        val items = seriesCoverActions(series(ReadingStatus.InProgress))

        assertEquals(
            listOf(
                CoverAction.Info,
                CoverAction.MarkRead,
                CoverAction.MarkUnread,
                CoverAction.RemoveFromLibrary,
            ),
            items.map { it.action },
        )
    }

    @Test
    fun `series MarkRead disabled when already fully read`() {
        val items = seriesCoverActions(series(ReadingStatus.Read))

        assertFalse(itemFor(items, CoverAction.MarkRead).enabled)
        assertTrue(itemFor(items, CoverAction.MarkUnread).enabled)
    }

    @Test
    fun `series MarkUnread disabled when untouched`() {
        val items = seriesCoverActions(series(ReadingStatus.Unread))

        assertTrue(itemFor(items, CoverAction.MarkRead).enabled)
        assertFalse(itemFor(items, CoverAction.MarkUnread).enabled)
    }

    @Test
    fun `series RemoveFromLibrary is always disabled`() {
        val items = seriesCoverActions(series(ReadingStatus.InProgress))

        assertFalse(itemFor(items, CoverAction.RemoveFromLibrary).enabled)
    }

    @Test
    fun `comic actions omit Convert when not convertible and EditMetadata when not wired`() {
        val cwp = ComicWithProgress(comic(), null)

        val items = comicCoverActions(cwp, isConvertible = false, hasEditMetadata = false)

        assertEquals(
            listOf(
                CoverAction.Info,
                CoverAction.MarkRead,
                CoverAction.MarkUnread,
                CoverAction.SetAsSeriesCover,
                CoverAction.RemoveFromLibrary,
            ),
            items.map { it.action },
        )
    }

    @Test
    fun `comic actions include Convert only when convertible`() {
        val cwp = ComicWithProgress(comic(), null)

        val items = comicCoverActions(cwp, isConvertible = true, hasEditMetadata = false)

        assertTrue(items.any { it.action == CoverAction.Convert })
    }

    @Test
    fun `comic actions include EditMetadata only when wired`() {
        val cwp = ComicWithProgress(comic(), null)

        val items = comicCoverActions(cwp, isConvertible = false, hasEditMetadata = true)

        assertTrue(items.any { it.action == CoverAction.EditMetadata })
    }

    @Test
    fun `comic MarkRead disabled once completed, MarkUnread enabled while any progress exists`() {
        val cwp = ComicWithProgress(comic(), progress(page = 119, completed = true))

        val items = comicCoverActions(cwp, isConvertible = false, hasEditMetadata = false)

        assertFalse(itemFor(items, CoverAction.MarkRead).enabled)
        assertTrue(itemFor(items, CoverAction.MarkUnread).enabled)
    }

    @Test
    fun `comic MarkUnread disabled with no progress at all`() {
        val cwp = ComicWithProgress(comic(), null)

        val items = comicCoverActions(cwp, isConvertible = false, hasEditMetadata = false)

        assertTrue(itemFor(items, CoverAction.MarkRead).enabled)
        assertFalse(itemFor(items, CoverAction.MarkUnread).enabled)
    }

    @Test
    fun `comic in-progress enables both MarkRead and MarkUnread`() {
        val cwp = ComicWithProgress(comic(), progress(page = 40, completed = false))

        val items = comicCoverActions(cwp, isConvertible = false, hasEditMetadata = false)

        assertTrue(itemFor(items, CoverAction.MarkRead).enabled)
        assertTrue(itemFor(items, CoverAction.MarkUnread).enabled)
    }
}
