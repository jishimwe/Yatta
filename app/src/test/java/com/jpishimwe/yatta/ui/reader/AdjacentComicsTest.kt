package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AdjacentComicsTest {
    private fun comic(
        id: Long,
        hash: String = "hash$id",
        title: String? = "Issue $id",
        coverThumbPath: String? = null,
    ) = Comic(
        id = id,
        seriesId = 1L,
        fileUri = "content://file/$id",
        comicHash = hash,
        format = "ZIP",
        pageCount = 10,
        coverThumbPath = coverThumbPath,
        title = title,
        seriesName = "Series A",
        issueNumber = id.toFloat(),
        addedAt = id,
    )

    private fun cwp(
        id: Long,
        hash: String = "hash$id",
        title: String? = "Issue $id",
    ) = ComicWithProgress(comic = comic(id, hash, title), progress = null)

    // -----------------------------------------------------------------------
    // selectAdjacentComics
    // -----------------------------------------------------------------------

    @Test
    fun `empty list returns null neighbours`() {
        val result = selectAdjacentComics(emptyList(), "hashX")
        assertNull(result.previous)
        assertNull(result.next)
    }

    @Test
    fun `hash not found returns null neighbours`() {
        val ordered = listOf(cwp(1), cwp(2), cwp(3))
        val result = selectAdjacentComics(ordered, "notInList")
        assertNull(result.previous)
        assertNull(result.next)
    }

    @Test
    fun `single item in series has no neighbours`() {
        val ordered = listOf(cwp(1))
        val result = selectAdjacentComics(ordered, "hash1")
        assertNull(result.previous)
        assertNull(result.next)
    }

    @Test
    fun `first item has no previous`() {
        val ordered = listOf(cwp(1), cwp(2), cwp(3))
        val result = selectAdjacentComics(ordered, "hash1")
        assertNull(result.previous)
        assertEquals(NeighbourComic(title = "Issue 2", coverThumbPath = null), result.next)
    }

    @Test
    fun `last item has no next`() {
        val ordered = listOf(cwp(1), cwp(2), cwp(3))
        val result = selectAdjacentComics(ordered, "hash3")
        assertEquals(NeighbourComic(title = "Issue 2", coverThumbPath = null), result.previous)
        assertNull(result.next)
    }

    @Test
    fun `middle item has both neighbours`() {
        val ordered = listOf(cwp(1), cwp(2), cwp(3))
        val result = selectAdjacentComics(ordered, "hash2")
        assertEquals(NeighbourComic(title = "Issue 1", coverThumbPath = null), result.previous)
        assertEquals(NeighbourComic(title = "Issue 3", coverThumbPath = null), result.next)
    }

    @Test
    fun `cover thumb path is forwarded to neighbour`() {
        val ordered =
            listOf(
                ComicWithProgress(
                    comic = comic(1, coverThumbPath = "/cache/thumb1.jpg"),
                    progress = null,
                ),
                cwp(2),
            )
        val result = selectAdjacentComics(ordered, "hash2")
        assertEquals("/cache/thumb1.jpg", result.previous?.coverThumbPath)
    }

    @Test
    fun `title falls back to seriesName then fileUri`() {
        val noTitle =
            ComicWithProgress(
                comic =
                    comic(5, title = null).copy(
                        seriesName = "My Series",
                        fileUri = "content://file/5.cbz",
                    ),
                progress = null,
            )
        val noTitleNoSeries =
            ComicWithProgress(
                comic =
                    comic(
                        6,
                        title = null,
                    ).copy(seriesName = null, fileUri = "content://a/b/c.cbz"),
                progress = null,
            )
        val ordered = listOf(noTitle, cwp(7), noTitleNoSeries)
        val result = selectAdjacentComics(ordered, "hash7")
        assertEquals("My Series", result.previous?.title)
        assertEquals("c.cbz", result.next?.title)
    }
}
