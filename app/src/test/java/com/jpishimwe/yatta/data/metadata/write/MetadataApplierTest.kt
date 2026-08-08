package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.LocalizedTitle
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.model.TitleSet
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class MetadataApplierTest {
    private val series =
        SeriesMetadata(
            id = "manga-1",
            title = "Monster",
            coverUrl = null,
            year = 1994,
            author = "Naoki Urasawa",
            artist = "Naoki Urasawa",
            status = "completed",
            demographic = "seinen",
            summary = "A gripping thriller.",
            genres = listOf("Psychological", "Thriller"),
            readingDirection = ReadingDirection.Rtl,
        )

    /** A file that already carries good metadata — the thing write-back used to bulldoze. */
    private val existing =
        ComicMetadata(
            pageCount = 182,
            title = "The Silver-Eyed Slayer",
            series = "Claymore (VIZ digital)",
            issueNumber = 3f,
            volume = 3,
            summary = "The file's own summary.",
            writer = "Norihiro Yagi",
            penciller = "Norihiro Yagi",
            genre = "Action",
            count = 4,
            web = "https://example.invalid/old",
            publisher = "VIZ Media",
            year = 2006,
            ageRating = "Teen",
            languageIso = "en",
            readingDirection = ReadingDirection.Ltr,
        )

    private val matched =
        MetadataWriteItem(
            comicId = 1,
            uri = "x",
            format = "CBZ",
            matchedVolume = "5",
            chapterCount = 8,
        )

    /** A series carrying the full localized-title spread, for the title-language tests below. */
    private val seriesWithTitles =
        series.copy(
            titles =
                TitleSet(
                    canonical = "Monster",
                    all =
                        listOf(
                            LocalizedTitle("en", "Monster"),
                            LocalizedTitle("ja-ro", "Monsutaa"),
                            LocalizedTitle("ja", "MONSTER"),
                        ),
                ),
            originalLanguage = "ja",
        )

    /**
     * The data-loss regression. `ComicInfoWriter` omits null fields and `CbzMetadataWriter` replaces
     * `ComicInfo.xml` wholesale, so any field the applier leaves null is *deleted from the user's
     * file*. MangaDex is not a source for these four, so the fetcher must not touch them.
     */
    @Test
    fun `fields MangaDex never provides survive the write`() {
        val metadata = MetadataApplier.buildComicMetadata(series, matched, existing)

        assertEquals("The Silver-Eyed Slayer", metadata.title)
        assertEquals("VIZ Media", metadata.publisher)
        assertEquals("Teen", metadata.ageRating)
        assertEquals("en", metadata.languageIso)
    }

    @Test
    fun `a fetched value wins over the file's`() {
        val metadata = MetadataApplier.buildComicMetadata(series, matched, existing)

        assertEquals("Monster", metadata.series)
        assertEquals("A gripping thriller.", metadata.summary)
        assertEquals("Naoki Urasawa", metadata.writer)
        assertEquals("Psychological, Thriller", metadata.genre)
        assertEquals(1994, metadata.year)
        assertEquals(ReadingDirection.Rtl, metadata.readingDirection)
        assertEquals("https://mangadex.org/title/manga-1", metadata.web)
        assertEquals(5, metadata.volume)
        assertEquals(5f, metadata.issueNumber)
        assertEquals(8, metadata.count)
    }

    @Test
    fun `a field the provider lacks keeps the file's`() {
        val sparse = series.copy(summary = null, author = null, year = null, genres = emptyList())

        val metadata = MetadataApplier.buildComicMetadata(sparse, matched, existing)

        assertEquals("The file's own summary.", metadata.summary)
        assertEquals("Norihiro Yagi", metadata.writer)
        assertEquals("Action", metadata.genre)
        assertEquals(2006, metadata.year)
    }

    /** Makes the label true: "Keep your volume numbers; apply title, author, and summary." */
    @Test
    fun `series info only keeps the file's own volume and number`() {
        val metadata =
            MetadataApplier.buildComicMetadata(
                series,
                matched.copy(applySeriesOnly = true),
                existing,
            )

        assertEquals(3, metadata.volume)
        assertEquals(3f, metadata.issueNumber)
        assertEquals(4, metadata.count)
        assertEquals("Monster", metadata.series)
    }

    /**
     * The Claymore case: MangaDex is missing 24 of 27 volumes, so most entries are unmatched. Having
     * no volume to write is a reason to leave the field alone, not to erase what the file had.
     */
    @Test
    fun `unmatched entry keeps the file's own volume and number`() {
        val unmatched = MetadataWriteItem(comicId = 1, uri = "x", format = "CBZ")

        val metadata = MetadataApplier.buildComicMetadata(series, unmatched, existing)

        assertEquals(3, metadata.volume)
        assertEquals(3f, metadata.issueNumber)
        assertEquals(4, metadata.count)
    }

    @Test
    fun `matched entry includes volume and count`() {
        val item =
            MetadataWriteItem(
                comicId = 1,
                uri = "x",
                format = "CBZ",
                matchedVolume = "5",
                chapterCount = 8,
            )
        val metadata = MetadataApplier.buildComicMetadata(series, item)

        assertEquals("Monster", metadata.series)
        assertEquals(5, metadata.volume)
        // Number mirrors the matched volume so it survives a re-scan (which reads Number as issue).
        assertEquals(5f, metadata.issueNumber)
        assertEquals(8, metadata.count)
        assertEquals("Naoki Urasawa", metadata.writer)
        assertEquals("Naoki Urasawa", metadata.penciller)
        assertEquals("A gripping thriller.", metadata.summary)
        assertEquals("Psychological, Thriller", metadata.genre)
        assertEquals("https://mangadex.org/title/manga-1", metadata.web)
        assertEquals(1994, metadata.year)
        assertEquals(ReadingDirection.Rtl, metadata.readingDirection)
    }

    @Test
    fun `applySeriesOnly omits volume and count even if matched, with no existing file metadata`() {
        val item =
            MetadataWriteItem(
                comicId = 1,
                uri = "x",
                format = "CBZ",
                matchedVolume = "5",
                chapterCount = 8,
                applySeriesOnly = true,
            )
        val metadata = MetadataApplier.buildComicMetadata(series, item)

        assertNull(metadata.volume)
        assertNull(metadata.issueNumber)
        assertNull(metadata.count)
        assertEquals("Monster", metadata.series)
    }

    @Test
    fun `unmatched entry has null volume and count, with no existing file metadata`() {
        val item = MetadataWriteItem(comicId = 1, uri = "x", format = "CBZ")
        val metadata = MetadataApplier.buildComicMetadata(series, item)

        assertNull(metadata.volume)
        assertNull(metadata.count)
    }

    @Test
    fun `empty genres yields null genre string`() {
        val metadata =
            MetadataApplier.buildComicMetadata(
                series.copy(genres = emptyList()),
                MetadataWriteItem(1, "x", "CBZ"),
            )
        assertNull(metadata.genre)
    }

    // --- title language (A1/D1) ---

    @Test
    fun `default title language writes the English series title`() {
        val metadata = MetadataApplier.buildComicMetadata(seriesWithTitles, matched, existing)

        assertEquals("Monster", metadata.series)
    }

    @Test
    fun `Romaji title language writes the romanized series title`() {
        val metadata =
            MetadataApplier.buildComicMetadata(
                seriesWithTitles,
                matched,
                existing,
                titleLanguage = TitleLanguage.Romaji,
            )

        assertEquals("Monsutaa", metadata.series)
    }

    @Test
    fun `Native title language writes the original-script series title`() {
        val metadata =
            MetadataApplier.buildComicMetadata(
                seriesWithTitles,
                matched,
                existing,
                titleLanguage = TitleLanguage.Native,
            )

        assertEquals("MONSTER", metadata.series)
    }

    @Test
    fun `a locked Series field ignores title language entirely`() {
        val locked = matched.copy(lockedFields = setOf(MetadataField.Series))

        val metadata =
            MetadataApplier.buildComicMetadata(
                seriesWithTitles,
                locked,
                existing,
                titleLanguage = TitleLanguage.Romaji,
            )

        assertEquals(existing.series, metadata.series)
    }

    @Test
    fun `Title is always the file's existing value, never the resolved series title`() {
        val metadata =
            MetadataApplier.buildComicMetadata(
                seriesWithTitles,
                matched,
                existing,
                titleLanguage = TitleLanguage.Native,
            )

        assertEquals(existing.title, metadata.title)
    }

    // --- Per-field locks (D3/D5, unified-modals) ---

    @Test
    fun `a locked Writer keeps existing writer even when the series has an author`() {
        val locked = matched.copy(lockedFields = setOf(MetadataField.Writer))

        val metadata = MetadataApplier.buildComicMetadata(series, locked, existing)

        assertEquals("Norihiro Yagi", metadata.writer)
        // Unlocked fields on the same item still take the fetched value.
        assertEquals("Monster", metadata.series)
        assertEquals("A gripping thriller.", metadata.summary)
    }

    @Test
    fun `an unlocked field takes the fetched value`() {
        val locked = matched.copy(lockedFields = setOf(MetadataField.Writer))

        val metadata = MetadataApplier.buildComicMetadata(series, locked, existing)

        assertEquals("Naoki Urasawa", metadata.penciller)
    }

    @Test
    fun `locking Volume also shields IssueNumber and Count`() {
        val locked = matched.copy(lockedFields = setOf(MetadataField.Volume))

        val metadata = MetadataApplier.buildComicMetadata(series, locked, existing)

        assertEquals(3, metadata.volume)
        assertEquals(3f, metadata.issueNumber)
        assertEquals(4, metadata.count)
    }

    @Test
    fun `every lockable field keeps existing when all are locked`() {
        val allLocked =
            matched.copy(
                lockedFields =
                    setOf(
                        MetadataField.Series,
                        MetadataField.Volume,
                        MetadataField.Summary,
                        MetadataField.Writer,
                        MetadataField.Penciller,
                        MetadataField.Genre,
                        MetadataField.Year,
                    ),
            )

        val metadata = MetadataApplier.buildComicMetadata(series, allLocked, existing)

        assertEquals(existing.series, metadata.series)
        assertEquals(existing.volume, metadata.volume)
        assertEquals(existing.issueNumber, metadata.issueNumber)
        assertEquals(existing.count, metadata.count)
        assertEquals(existing.summary, metadata.summary)
        assertEquals(existing.writer, metadata.writer)
        assertEquals(existing.penciller, metadata.penciller)
        assertEquals(existing.genre, metadata.genre)
        assertEquals(existing.year, metadata.year)
        // Locks don't gate readingDirection — no MetadataField case models it (D3 scope).
        assertEquals(ReadingDirection.Rtl, metadata.readingDirection)
    }

    @Test
    fun `unmodeled fields survive regardless of locks`() {
        val locked = matched.copy(lockedFields = MetadataField.entries.toSet())

        val metadata = MetadataApplier.buildComicMetadata(series, locked, existing)

        assertEquals("The Silver-Eyed Slayer", metadata.title)
        assertEquals("VIZ Media", metadata.publisher)
        assertEquals("Teen", metadata.ageRating)
        assertEquals("en", metadata.languageIso)
    }

    // --- chapterNumber (chapter-aware matching) ---

    /** The core fix: a chapter file's Number must survive write-back, not get bulldozed by Volume. */
    @Test
    fun `chapterNumber set writes Volume as the matched volume and Number as the chapter`() {
        val item = matched.copy(chapterNumber = 1050f)

        val metadata = MetadataApplier.buildComicMetadata(series, item, existing)

        assertEquals(5, metadata.volume)
        assertEquals(1050f, metadata.issueNumber)
        assertEquals(8, metadata.count)
    }

    @Test
    fun `applySeriesOnly omits Number and Volume even when chapterNumber is set`() {
        val item = matched.copy(chapterNumber = 1050f, applySeriesOnly = true)

        val metadata = MetadataApplier.buildComicMetadata(series, item, existing)

        assertEquals(3, metadata.volume)
        assertEquals(3f, metadata.issueNumber)
        assertEquals(4, metadata.count)
    }

    @Test
    fun `a Volume lock shields Number even when chapterNumber is set`() {
        val item = matched.copy(chapterNumber = 1050f, lockedFields = setOf(MetadataField.Volume))

        val metadata = MetadataApplier.buildComicMetadata(series, item, existing)

        assertEquals(3, metadata.volume)
        assertEquals(3f, metadata.issueNumber)
        assertEquals(4, metadata.count)
    }

    @Test
    fun `null chapterNumber keeps mirroring the matched volume as before`() {
        val metadata = MetadataApplier.buildComicMetadata(series, matched, existing)

        assertEquals(5, metadata.volume)
        assertEquals(5f, metadata.issueNumber)
    }
}
