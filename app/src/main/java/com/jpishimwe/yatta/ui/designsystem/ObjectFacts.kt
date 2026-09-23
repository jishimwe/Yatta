package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicFacts
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesFacts

/**
 * [SeriesFacts] resolved into the exact phrase every adopting surface now shares — one canonical
 * wording per fact, replacing the three that used to disagree (modal-grammar plan, finding 3).
 * Each surface still composes its own subset/order from these fields; only the *wording* is
 * guaranteed to agree.
 */
data class SeriesFactsStrings(
    val volumeCount: String,
    val completedCount: String,
    val matched: String,
    val status: String?,
    val direction: String?,
)

@Composable
fun seriesFactsStrings(facts: SeriesFacts): SeriesFactsStrings =
    SeriesFactsStrings(
        volumeCount =
            pluralStringResource(
                R.plurals.library_volume_count_badge,
                facts.volumeCount,
                facts.volumeCount,
            ),
        completedCount =
            pluralStringResource(
                R.plurals.series_info_read_count,
                facts.volumeCount,
                facts.completedCount,
                facts.volumeCount,
            ),
        matched =
            stringResource(
                if (facts.matched) R.string.series_info_matched else R.string.series_info_unmatched,
            ),
        status = facts.status?.replaceFirstChar(Char::uppercase),
        direction = facts.direction?.let { if (it == ReadingDirection.Rtl) "RTL" else "LTR" },
    )

/** [ComicFacts] resolved the same way — see [seriesFactsStrings]'s doc. */
data class ComicFactsStrings(
    val format: String,
    val pageCount: String?,
    val volumeLabel: String?,
)

@Composable
fun comicFactsStrings(facts: ComicFacts): ComicFactsStrings =
    ComicFactsStrings(
        format = facts.format,
        pageCount =
            if (facts.pageCount > 0) {
                pluralStringResource(
                    R.plurals.library_page_count_badge,
                    facts.pageCount,
                    facts.pageCount,
                )
            } else {
                null
            },
        volumeLabel =
            facts.volumeNumberText?.let {
                stringResource(R.string.metadata_match_entry_volume, it)
            },
    )
