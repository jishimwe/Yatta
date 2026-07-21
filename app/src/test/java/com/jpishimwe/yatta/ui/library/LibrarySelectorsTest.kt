package com.jpishimwe.yatta.ui.library

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.HeroKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LibrarySelectorsTest {
    // -----------------------------------------------------------------------
    // Fixture helpers
    // -----------------------------------------------------------------------

    private fun comic(
        id: Long,
        seriesId: Long = 1L,
        pageCount: Int = 10,
        issueNumber: Float? = id.toFloat(),
    ) = Comic(
        id = id,
        seriesId = seriesId,
        fileUri = "content://file/$id",
        comicHash = "hash$id",
        format = "ZIP",
        pageCount = pageCount,
        coverThumbPath = null,
        title = "Issue $id",
        seriesName = "Series",
        issueNumber = issueNumber,
        addedAt = id,
    )

    private fun progress(
        comicHash: String,
        page: Int = 0,
        completed: Boolean = false,
        lastReadAt: Long = 0L,
    ) = ReadProgress(
        comicHash = comicHash,
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Smart,
        completed = completed,
        lastReadAt = lastReadAt,
    )

    private fun cwp(
        id: Long,
        seriesId: Long = 1L,
        page: Int = 0,
        completed: Boolean = false,
        lastReadAt: Long = 0L,
        issueNumber: Float? = id.toFloat(),
    ): ComicWithProgress {
        val c = comic(id, seriesId, issueNumber = issueNumber)
        val p =
            if (page > 0 ||
                completed
            ) {
                progress(c.comicHash, page, completed, lastReadAt)
            } else {
                null
            }
        return ComicWithProgress(c, p)
    }

    private fun series(
        id: Long,
        name: String = "Series $id",
    ) = Series(
        id = id,
        libraryId = 1L,
        name = name,
        coverThumbPath = null,
        readingDirection = null,
        comicCount = 5,
        readingStatus = ReadingStatus.Unread,
    )

    // -----------------------------------------------------------------------
    // selectRecentlyAddedSeries
    // -----------------------------------------------------------------------

    @Test
    fun `selectRecentlyAddedSeries returns empty when recentlyAdded is empty`() {
        assertEquals(
            emptyList<Series>(),
            selectRecentlyAddedSeries(
                recentlyAdded = emptyList(),
                series = listOf(series(1L)),
            ),
        )
    }

    @Test
    fun `selectRecentlyAddedSeries maps and dedupes recentlyAdded to series`() {
        val recentlyAdded =
            listOf(
                cwp(101L, seriesId = 10L),
                cwp(102L, seriesId = 20L),
                cwp(103L, seriesId = 10L),
            )
        val seriesList =
            listOf(
                series(10L),
                series(20L),
                series(30L),
            )
        val result = selectRecentlyAddedSeries(recentlyAdded, seriesList)
        assertEquals(
            listOf(10L, 20L),
            result.map { it.id },
        )
    }

    // -----------------------------------------------------------------------
    // selectHeroContent
    // -----------------------------------------------------------------------

    @Test
    fun `selectHeroContent returns null when all lists empty`() {
        assertNull(selectHeroContent(emptyList(), emptyList(), emptyList()))
    }

    @Test
    fun `selectHeroContent prefers continueReading tomes`() {
        val inProgress = listOf(cwp(1L, page = 3), cwp(2L, page = 5))
        val content = selectHeroContent(inProgress, emptyList(), emptyList())
        assertNotNull(content)
        assertEquals(HeroKind.ContinueReading, content!!.kind)
        assertEquals(2, content.pages.size)
    }

    @Test
    fun `selectHeroContent falls to recentlyAdded series when no inProgress`() {
        val recentlyAdded = listOf(cwp(1L, seriesId = 10L), cwp(2L, seriesId = 20L))
        val seriesList = listOf(series(10L, "X-Men"), series(20L, "Batman"), series(30L, "Other"))
        val content = selectHeroContent(emptyList(), recentlyAdded, seriesList)
        assertNotNull(content)
        assertEquals(HeroKind.RecentlyAdded, content!!.kind)
        // deduped to two distinct series (10 and 20), not 3
        assertEquals(2, content.pages.size)
    }

    @Test
    fun `selectHeroContent dedupes recentlyAdded to distinct series`() {
        // Two comics from the same series
        val recentlyAdded = listOf(cwp(1L, seriesId = 10L), cwp(2L, seriesId = 10L))
        val seriesList = listOf(series(10L))
        val content = selectHeroContent(emptyList(), recentlyAdded, seriesList)
        assertNotNull(content)
        assertEquals(HeroKind.RecentlyAdded, content!!.kind)
        assertEquals(1, content.pages.size)
    }

    @Test
    fun `selectHeroContent falls through to Library when recentlyAdded series not found`() {
        // recentlyAdded references seriesId 99 which doesn't exist in series list
        val recentlyAdded = listOf(cwp(1L, seriesId = 99L))
        val seriesList = listOf(series(10L), series(20L))
        val content = selectHeroContent(emptyList(), recentlyAdded, seriesList)
        assertNotNull(content)
        assertEquals(HeroKind.Library, content!!.kind)
        assertEquals(2, content.pages.size)
    }

    @Test
    fun `selectHeroContent falls to Library series when no inProgress and no recentlyAdded`() {
        val seriesList = listOf(series(1L), series(2L))
        val content = selectHeroContent(emptyList(), emptyList(), seriesList)
        assertNotNull(content)
        assertEquals(HeroKind.Library, content!!.kind)
        assertEquals(2, content.pages.size)
    }

    @Test
    fun `selectHeroContent continueReading wins over recentlyAdded and series`() {
        val inProgress = listOf(cwp(1L, page = 2))
        val recentlyAdded = listOf(cwp(2L))
        val seriesList = listOf(series(1L))
        val content = selectHeroContent(inProgress, recentlyAdded, seriesList)
        assertEquals(HeroKind.ContinueReading, content!!.kind)
    }

    // -----------------------------------------------------------------------
    // selectFeaturedComic
    // -----------------------------------------------------------------------

    @Test
    fun `selectFeaturedComic returns null for empty list`() {
        assertNull(selectFeaturedComic(emptyList()))
    }

    @Test
    fun `selectFeaturedComic returns first comic when no progress`() {
        val comics = listOf(cwp(1L), cwp(2L), cwp(3L))
        assertEquals(1L, selectFeaturedComic(comics)!!.comic.id)
    }

    @Test
    fun `selectFeaturedComic prefers in-progress over first`() {
        val comics =
            listOf(
                cwp(1L), // no progress
                cwp(2L, page = 3, lastReadAt = 100L), // in progress
            )
        assertEquals(2L, selectFeaturedComic(comics)!!.comic.id)
    }

    @Test
    fun `selectFeaturedComic picks most recent in-progress by lastReadAt`() {
        val comics =
            listOf(
                cwp(1L, page = 2, lastReadAt = 50L),
                cwp(2L, page = 5, lastReadAt = 200L),
                cwp(3L, page = 1, lastReadAt = 100L),
            )
        assertEquals(2L, selectFeaturedComic(comics)!!.comic.id)
    }

    @Test
    fun `selectFeaturedComic ignores completed comics for in-progress selection`() {
        val comics =
            listOf(
                cwp(1L),
                cwp(2L, page = 9, completed = true, lastReadAt = 999L), // completed, skip
                cwp(3L, page = 3, lastReadAt = 100L), // in progress
            )
        assertEquals(3L, selectFeaturedComic(comics)!!.comic.id)
    }

    @Test
    fun `selectFeaturedComic falls back to first when only completed exist`() {
        val comics =
            listOf(
                cwp(1L, page = 9, completed = true),
                cwp(2L, page = 9, completed = true),
            )
        // no in-progress → first
        assertEquals(1L, selectFeaturedComic(comics)!!.comic.id)
    }

    // -----------------------------------------------------------------------
    // selectReadTarget
    // -----------------------------------------------------------------------

    @Test
    fun `selectReadTarget returns null for empty list`() {
        assertNull(selectReadTarget(emptyList()))
    }

    @Test
    fun `selectReadTarget picks most-recently-read in-progress tome`() {
        val comics =
            listOf(
                cwp(1L, page = 2, lastReadAt = 50L),
                cwp(2L, page = 5, lastReadAt = 200L),
                cwp(3L, page = 1, lastReadAt = 100L),
            )
        assertEquals(2L, selectReadTarget(comics)!!.comic.id)
    }

    @Test
    fun `selectReadTarget picks first unread tome in incoming order when no in-progress`() {
        // The contract (item 4, series-page review): selectReadTarget trusts the incoming order
        // rather than re-deriving it — the DAO already returns
        // `issue_number ASC NULLS LAST, title ASC`, so callers must pass a list already in that
        // order. Issue 1: completed, issue 2: unread, issue 3: unread, passed in DAO order.
        val c1 = cwp(1L, page = 10, completed = true) // read
        val c2 = cwp(2L) // unread
        val c3 = cwp(3L) // unread
        val comics = listOf(c1, c2, c3)
        assertEquals(2L, selectReadTarget(comics)!!.comic.id)
    }

    @Test
    fun `selectReadTarget falls back to first tome in incoming order when all are read`() {
        // All completed, passed in DAO order. Should return issue 1.
        val c1 = cwp(1L, page = 10, completed = true)
        val c2 = cwp(2L, page = 10, completed = true)
        val c3 = cwp(3L, page = 10, completed = true)
        val comics = listOf(c1, c2, c3)
        assertEquals(1L, selectReadTarget(comics)!!.comic.id)
    }

    @Test
    fun `selectReadTarget trusts DAO order over issue number for an unnumbered volume`() {
        // Locks the exact bug item 4 fixed: the old implementation re-sorted with
        // `compareBy { it.comic.issueNumber }`, and Kotlin's nullable compareBy puts nulls
        // *first* — the opposite of the DAO's `issue_number ASC NULLS LAST`. So a numbered
        // unread volume followed (in DAO order) by an unnumbered unread volume must still pick
        // the numbered one, matching the DAO order rather than a null-first re-sort.
        val numbered = cwp(1L, issueNumber = 3f) // unread, numbered
        val unnumbered = cwp(2L, issueNumber = null) // unread, no issue number
        val comics = listOf(numbered, unnumbered)
        assertEquals(1L, selectReadTarget(comics)!!.comic.id)
    }
}
