package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/**
 * Cross-checked against [MetadataApplierTest]'s own fixtures (same `series`/`existing`/`matched`) so
 * the diff projection and the write it's previewing cannot disagree (match-review-diff plan Stage 3
 * task 11).
 */
class MetadataDiffTest {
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

    private fun diffFor(
        field: MetadataField,
        diffs: List<MetadataFieldDiff>,
    ) = diffs.first { it.field == field }

    @Test
    fun `a fetched value wins over the file's, mirroring buildComicMetadata`() {
        val diffs = MetadataDiff.project(series, matched, existing)
        val applied = MetadataApplier.buildComicMetadata(series, matched, existing)

        assertEquals(applied.series, diffFor(MetadataField.Series, diffs).incoming)
        assertEquals(DiffFieldStatus.Changed, diffFor(MetadataField.Series, diffs).status)
        assertEquals("Claymore (VIZ digital)", diffFor(MetadataField.Series, diffs).current)

        assertEquals(applied.volume.toString(), diffFor(MetadataField.Volume, diffs).incoming)
        assertEquals(DiffFieldStatus.Changed, diffFor(MetadataField.Volume, diffs).status)

        assertEquals(applied.summary, diffFor(MetadataField.Summary, diffs).incoming)
        assertEquals(DiffFieldStatus.Changed, diffFor(MetadataField.Summary, diffs).status)
    }

    @Test
    fun `series info only marks Volume and IssueNumber not applicable, not merely unchanged`() {
        val seriesOnly = matched.copy(applySeriesOnly = true)
        val diffs = MetadataDiff.project(series, seriesOnly, existing)

        assertEquals(DiffFieldStatus.NotApplicable, diffFor(MetadataField.Volume, diffs).status)
        assertEquals(
            DiffFieldStatus.NotApplicable,
            diffFor(MetadataField.IssueNumber, diffs).status,
        )
        // Series-level fields still apply under series-info-only.
        assertEquals(DiffFieldStatus.Changed, diffFor(MetadataField.Series, diffs).status)
        assertEquals("Monster", diffFor(MetadataField.Series, diffs).incoming)
    }

    @Test
    fun `unmatched entry reports Volume and IssueNumber as unchanged, not not-applicable`() {
        val unmatched = MetadataWriteItem(comicId = 1, uri = "x", format = "CBZ")
        val diffs = MetadataDiff.project(series, unmatched, existing)

        assertEquals(DiffFieldStatus.Unchanged, diffFor(MetadataField.Volume, diffs).status)
        assertEquals("3", diffFor(MetadataField.Volume, diffs).current)
        assertEquals("3", diffFor(MetadataField.Volume, diffs).incoming)
    }

    @Test
    fun `a locked Writer shows the fetched value struck through while current is retained`() {
        val locked = matched.copy(lockedFields = setOf(MetadataField.Writer))
        val diffs = MetadataDiff.project(series, locked, existing)
        val writerDiff = diffFor(MetadataField.Writer, diffs)

        assertEquals(DiffFieldStatus.Locked, writerDiff.status)
        assertEquals("Norihiro Yagi", writerDiff.current)
        // What the fetch *would* have written, shown so the lock's effect is visible before the write.
        assertEquals("Naoki Urasawa", writerDiff.incoming)

        // Unlocked fields on the same item still report Changed normally.
        assertEquals(DiffFieldStatus.Changed, diffFor(MetadataField.Series, diffs).status)
    }

    @Test
    fun `locking Volume also reports IssueNumber as locked, mirroring buildComicMetadata`() {
        val locked = matched.copy(lockedFields = setOf(MetadataField.Volume))
        val diffs = MetadataDiff.project(series, locked, existing)

        assertEquals(DiffFieldStatus.Locked, diffFor(MetadataField.Volume, diffs).status)
        assertEquals(DiffFieldStatus.Locked, diffFor(MetadataField.IssueNumber, diffs).status)
        assertEquals("3", diffFor(MetadataField.Volume, diffs).current)
        assertEquals("5", diffFor(MetadataField.Volume, diffs).incoming)
        assertEquals("3.0", diffFor(MetadataField.IssueNumber, diffs).current)
        assertEquals("5.0", diffFor(MetadataField.IssueNumber, diffs).incoming)
    }

    @Test
    fun `a field the provider lacks reports unchanged rather than changed`() {
        val sparse = series.copy(summary = null, author = null, year = null, genres = emptyList())
        val diffs = MetadataDiff.project(sparse, matched, existing)

        assertEquals(DiffFieldStatus.Unchanged, diffFor(MetadataField.Summary, diffs).status)
        assertEquals("The file's own summary.", diffFor(MetadataField.Summary, diffs).current)
        assertEquals("The file's own summary.", diffFor(MetadataField.Summary, diffs).incoming)
    }

    @Test
    fun `does not project Title or Publisher, which the applier never overlays`() {
        val diffs = MetadataDiff.project(series, matched, existing)

        assertEquals(null, diffs.find { it.field == MetadataField.Title })
        assertEquals(null, diffs.find { it.field == MetadataField.Publisher })
    }
}
