package com.jpishimwe.yatta.model

import com.jpishimwe.yatta.R
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HeroFactsTest {
    // -----------------------------------------------------------------------
    // Fixture helpers
    // -----------------------------------------------------------------------

    private fun series(
        id: Long = 10L,
        comicCount: Int = 12,
        completedCount: Int = 0,
    ) = Series(
        id = id,
        libraryId = 1L,
        name = "Series X",
        coverThumbPath = null,
        readingDirection = null,
        comicCount = comicCount,
        readingStatus = ReadingStatus.Unread,
        completedCount = completedCount,
    )

    private fun comic(
        pageCount: Int = 180,
        issueNumber: Float? = 11f,
        numberKind: NumberKind? = NumberKind.Volume,
        seriesName: String? = "Series X",
        title: String? = null,
    ) = Comic(
        id = 1L,
        seriesId = 10L,
        fileUri = "",
        comicHash = "hash",
        format = "CBZ",
        pageCount = pageCount,
        coverThumbPath = null,
        title = title,
        seriesName = seriesName,
        issueNumber = issueNumber,
        numberKind = numberKind,
        addedAt = 0L,
    )

    private fun progress(page: Int) =
        ReadProgress(
            comicHash = "hash",
            page = page,
            readingMode = ReadingMode.Single,
            direction = ReadingDirection.Ltr,
            fitMode = FitMode.Screen,
            completed = false,
            lastReadAt = 0L,
        )

    private fun metadata(
        author: String? = "Naoki Urasawa",
        artist: String? = "Naoki Urasawa",
        year: Int? = 2021,
        demographic: String? = "seinen",
        status: String? = "completed",
        genres: List<String> = listOf("Mystery", "Sci-Fi"),
    ) = SeriesMetadata(
        id = "mdx-1",
        title = "Series X",
        coverUrl = null,
        year = year,
        author = author,
        artist = artist,
        status = status,
        demographic = demographic,
        summary = "Summary text",
        genres = genres,
    )

    // -----------------------------------------------------------------------
    // heroNumeralLabel
    // -----------------------------------------------------------------------

    @Test
    fun `heroNumeralLabel maps every NumberKind`() {
        assertEquals(R.string.hero_kind_volume, heroNumeralLabel(NumberKind.Volume))
        assertEquals(R.string.hero_kind_chapter, heroNumeralLabel(NumberKind.Chapter))
        assertEquals(R.string.hero_kind_issue, heroNumeralLabel(NumberKind.Issue))
        assertEquals(R.string.hero_kind_tome, heroNumeralLabel(NumberKind.Tome))
        assertEquals(R.string.hero_kind_book, heroNumeralLabel(NumberKind.Book))
        assertEquals(R.string.hero_kind_part, heroNumeralLabel(NumberKind.Part))
    }

    @Test
    fun `heroNumeralLabel falls back to the neutral hash for Unknown`() {
        // Not null: a parsed number whose *kind* we can't classify is still a number worth showing,
        // and suppressing it left the marquee empty on every row of a real library. See the function.
        assertEquals(R.string.hero_kind_number, heroNumeralLabel(NumberKind.Unknown))
    }

    @Test
    fun `an unclassified but numbered tome still gets a numeral`() {
        val comic = comic(issueNumber = 3f, numberKind = null)
        val subject = HeroSubject.Tome(ComicWithProgress(comic, null))
        assertEquals(HeroNumeral(NumberKind.Unknown, 3f), subject.numeral)
    }

    // -----------------------------------------------------------------------
    // heroFactLines
    // -----------------------------------------------------------------------

    @Test
    fun `heroFactLines with no metadata is position only`() {
        val lines = heroFactLines(HeroSubject.Collection(series(), next = null))
        assertEquals(1, lines.size)
        assertTrue(lines.single() is HeroFactLine.Position)
    }

    @Test
    fun `heroFactLines with full metadata rotates position creator details genres in order`() {
        val lines = heroFactLines(HeroSubject.Collection(series(), null, metadata()))
        assertEquals(4, lines.size)
        assertTrue(lines[0] is HeroFactLine.Position)
        assertTrue(lines[1] is HeroFactLine.Creator)
        assertTrue(lines[2] is HeroFactLine.Details)
        assertTrue(lines[3] is HeroFactLine.Genres)
    }

    @Test
    fun `heroFactLines reports a series read count against its total`() {
        val subject = HeroSubject.Collection(series(comicCount = 12, completedCount = 3), null)
        val position = heroFactLines(subject).single() as HeroFactLine.Position
        assertEquals(3, position.read)
        assertEquals(12, position.total)
        assertFalse(position.isTome)
    }

    @Test
    fun `heroFactLines reports a tome page against its page count`() {
        val subject = HeroSubject.Tome(ComicWithProgress(comic(pageCount = 180), progress(41)))
        val position = heroFactLines(subject).single() as HeroFactLine.Position
        assertEquals(41, position.read)
        assertEquals(180, position.total)
        assertTrue(position.isTome)
    }

    @Test
    fun `heroFactLines drops the position slot when a tome has no page count`() {
        // A "page 3 of 0" readout is worse than no line at all — and a blank slot would leave the
        // rotating line missing for a whole dwell, which is why it's dropped here and not in the UI.
        val subject = HeroSubject.Tome(ComicWithProgress(comic(pageCount = 0), null))
        assertTrue(heroFactLines(subject).isEmpty())
    }

    @Test
    fun `heroFactLines drops the position slot when a series has no volumes`() {
        assertTrue(heroFactLines(HeroSubject.Collection(series(comicCount = 0), null)).isEmpty())
    }

    @Test
    fun `heroFactLines dedupes a creator who is both author and artist`() {
        val lines = heroFactLines(HeroSubject.Collection(series(), null, metadata()))
        val creator = lines.filterIsInstance<HeroFactLine.Creator>().single()
        assertEquals(listOf("Naoki Urasawa"), creator.names)
    }

    @Test
    fun `heroFactLines keeps author and artist when they differ`() {
        val meta = metadata(author = "Tsugumi Ohba", artist = "Takeshi Obata")
        val lines = heroFactLines(HeroSubject.Collection(series(), null, meta))
        val creator = lines.filterIsInstance<HeroFactLine.Creator>().single()
        assertEquals(listOf("Tsugumi Ohba", "Takeshi Obata"), creator.names)
    }

    @Test
    fun `heroFactLines drops a blank creator rather than emitting an empty line`() {
        val meta = metadata(author = "  ", artist = null)
        val lines = heroFactLines(HeroSubject.Collection(series(), null, meta))
        assertTrue(lines.none { it is HeroFactLine.Creator })
    }

    @Test
    fun `heroFactLines drops details and genres when metadata carries neither`() {
        val meta = metadata(year = null, demographic = null, status = null, genres = emptyList())
        val lines = heroFactLines(HeroSubject.Collection(series(), null, meta))
        assertTrue(lines.none { it is HeroFactLine.Details })
        assertTrue(lines.none { it is HeroFactLine.Genres })
    }

    @Test
    fun `heroFactLines caps genres at three so the line cannot wrap`() {
        val meta = metadata(genres = listOf("A", "B", "C", "D", "E"))
        val lines = heroFactLines(HeroSubject.Collection(series(), null, meta))
        val genres = lines.filterIsInstance<HeroFactLine.Genres>().single()
        assertEquals(listOf("A", "B", "C"), genres.genres)
    }

    // -----------------------------------------------------------------------
    // HeroSubject
    // -----------------------------------------------------------------------

    @Test
    fun `a tome numeral is its own issue number and kind`() {
        val comic = comic(issueNumber = 42f, numberKind = NumberKind.Chapter)
        val subject = HeroSubject.Tome(ComicWithProgress(comic, null))
        assertEquals(HeroNumeral(NumberKind.Chapter, 42f), subject.numeral)
    }

    @Test
    fun `an unnumbered tome has no numeral`() {
        val subject = HeroSubject.Tome(ComicWithProgress(comic(issueNumber = null), null))
        assertNull(subject.numeral)
    }

    @Test
    fun `a collection numeral is the volume its button opens`() {
        val next = ComicWithProgress(comic(issueNumber = 7f, numberKind = NumberKind.Issue), null)
        val subject = HeroSubject.Collection(series(), next)
        assertEquals(HeroNumeral(NumberKind.Issue, 7f), subject.numeral)
        assertEquals(next, subject.target)
    }

    @Test
    fun `an empty collection has no numeral and no target`() {
        val subject = HeroSubject.Collection(series(), next = null)
        assertNull(subject.numeral)
        assertNull(subject.target)
    }

    @Test
    fun `a tome titles itself with its series name so the numeral is not restated`() {
        val comic = comic(seriesName = "Pluto", title = "Pluto Vol. 3")
        assertEquals("Pluto", HeroSubject.Tome(ComicWithProgress(comic, null)).title)
    }

    @Test
    fun `a tome with no series name falls back to its display label`() {
        val comic = comic(seriesName = null, title = "Loose Comic.cbz")
        assertEquals("Loose Comic", HeroSubject.Tome(ComicWithProgress(comic, null)).title)
    }

    @Test
    fun `each subject knows the shared-element key its screen may claim`() {
        val collection = HeroSubject.Collection(series(id = 10L), null)
        assertEquals("series-cover-10", collection.sharedElementKey)
        val tome = HeroSubject.Tome(ComicWithProgress(comic(), null))
        assertEquals("comic-cover-hash", tome.sharedElementKey)
    }

    // -----------------------------------------------------------------------
    // HeroSubjects
    // -----------------------------------------------------------------------

    @Test
    fun `seriesIds dedupes tomes that share a series`() {
        val subjects =
            HeroSubjects(
                subjects =
                    listOf(
                        HeroSubject.Tome(ComicWithProgress(comic(), null)),
                        HeroSubject.Tome(ComicWithProgress(comic(), null)),
                        HeroSubject.Collection(series(id = 20L), null),
                    ),
                kind = HeroKind.ContinueReading,
            )
        assertEquals(listOf(10L, 20L), subjects.seriesIds())
    }

    @Test
    fun `withMetadata matches each subject to its own series`() {
        val subjects =
            HeroSubjects(
                subjects =
                    listOf(
                        HeroSubject.Tome(ComicWithProgress(comic(), null)),
                        HeroSubject.Collection(series(id = 20L), null),
                    ),
                kind = HeroKind.ContinueReading,
            )
        val decorated =
            subjects.withMetadata(
                mapOf(10L to metadata(author = "A"), 20L to metadata(author = "B")),
            )
        assertEquals("A", decorated.subjects[0].metadata?.author)
        assertEquals("B", decorated.subjects[1].metadata?.author)
        assertEquals(HeroKind.ContinueReading, decorated.kind)
    }

    @Test
    fun `withMetadata leaves an unmatched series null rather than borrowing a sibling`() {
        val subjects =
            HeroSubjects(
                subjects = listOf(HeroSubject.Collection(series(id = 20L), null)),
                kind = HeroKind.RecentlyAdded,
            )
        assertNull(
            subjects
                .withMetadata(mapOf(10L to metadata()))
                .subjects
                .single()
                .metadata,
        )
    }
}
