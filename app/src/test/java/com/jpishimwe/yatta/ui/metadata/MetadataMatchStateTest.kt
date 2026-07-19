package com.jpishimwe.yatta.ui.metadata

import com.jpishimwe.yatta.data.metadata.match.MatchEntry
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** [MetadataMatchUiState.Review.lockedCount] (match-review-diff plan Stage 2) — must agree with
 * [com.jpishimwe.yatta.data.scan.MetadataWriteWorker]'s own gating: a skipped volume never enters
 * the write plan, locked or not, so it must never count toward "N volumes have locked fields". */
class MetadataMatchStateTest {
    private val series =
        SeriesMetadata(
            id = "manga-1",
            title = "Monster",
            coverUrl = null,
            year = null,
            author = null,
            artist = null,
            status = null,
            demographic = null,
            summary = null,
        )

    private fun comic(id: Long) =
        Comic(
            id = id,
            seriesId = 10L,
            fileUri = "content://x/$id",
            comicHash = "hash-$id",
            format = "CBZ",
            pageCount = 20,
            coverThumbPath = null,
            title = null,
            seriesName = "Monster",
            issueNumber = id.toFloat(),
            addedAt = 0,
        )

    private fun entry(
        comicId: Long,
        skipped: Boolean = false,
    ) = MatchEntry(comicId = comicId, issueNumber = comicId.toFloat(), skipped = skipped)

    @Test
    fun `lockedCount is zero when no entry has locked fields`() {
        val review =
            MetadataMatchUiState.Review(
                series = series,
                entries =
                    listOf(
                        MatchReviewEntry(comic(1), entry(1)),
                        MatchReviewEntry(comic(2), entry(2)),
                    ),
            )

        assertEquals(0, review.lockedCount)
    }

    @Test
    fun `lockedCount counts included entries with at least one locked field`() {
        val review =
            MetadataMatchUiState.Review(
                series = series,
                entries =
                    listOf(
                        MatchReviewEntry(
                            comic(1),
                            entry(1),
                            lockedFields = setOf(MetadataField.Writer),
                        ),
                        MatchReviewEntry(comic(2), entry(2), lockedFields = emptySet()),
                        MatchReviewEntry(
                            comic(3),
                            entry(3),
                            lockedFields = setOf(MetadataField.Genre, MetadataField.Year),
                        ),
                    ),
            )

        assertEquals(2, review.lockedCount)
    }

    @Test
    fun `lockedCount excludes skipped entries even when they have locked fields`() {
        // A skipped volume is never in confirmWriteBack's items, so its lock is never actually
        // exercised by this write-back — counting it would claim credit the lock isn't earning here.
        val review =
            MetadataMatchUiState.Review(
                series = series,
                entries =
                    listOf(
                        MatchReviewEntry(
                            comic(1),
                            entry(1, skipped = true),
                            lockedFields = setOf(MetadataField.Writer),
                        ),
                        MatchReviewEntry(
                            comic(2),
                            entry(2),
                            lockedFields = setOf(MetadataField.Genre),
                        ),
                    ),
            )

        assertEquals(1, review.lockedCount)
    }
}
