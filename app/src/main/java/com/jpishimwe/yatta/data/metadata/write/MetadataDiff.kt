package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata

/** Where a diffed field stands relative to the write [MetadataApplier] would actually perform. */
enum class DiffFieldStatus {
    /** Incoming differs from current and will be written. */
    Changed,

    /** Incoming equals current — nothing this write would actually change. */
    Unchanged,

    /** Shielded by a lock (D3/D5) — [MetadataFieldDiff.incoming] is what would have been written
     * absent the lock; [MetadataFieldDiff.current] is what the write actually keeps. */
    Locked,

    /** Out of scope for this write ("series info only") rather than merely unchanged — Volume/
     * IssueNumber sit out of a series-only batch regardless of what they'd otherwise resolve to. */
    NotApplicable,
}

data class MetadataFieldDiff(
    val field: MetadataField,
    val current: String?,
    val incoming: String?,
    val status: DiffFieldStatus,
)

/**
 * Projects [MetadataApplier.buildComicMetadata]'s outcome as a field-by-field diff — current vs.
 * incoming — for the match review (match-review-diff plan Stage 3). Renders the applier's actual
 * output rather than re-deriving the overlay rule a second time, so a change to that rule changes
 * this preview by construction.
 *
 * [MetadataFieldDiff.incoming] is always computed **as if nothing on [item] were locked** — the
 * value the fetch would write absent any shield — so a locked field can show what it's being
 * protected *from*, per D3/D5's "visibly honoured before the write" requirement. [DiffFieldStatus]
 * is what tells the caller whether that incoming value actually lands.
 *
 * Only the fields the applier can actually change from a fetch are projected —
 * [MetadataField.Title] and [MetadataField.Publisher] are always `existing` verbatim (see
 * [MetadataApplier]'s own doc), so a diff row for either would only ever read "unchanged" and add
 * noise rather than information.
 */
object MetadataDiff {
    fun project(
        series: SeriesMetadata,
        item: MetadataWriteItem,
        existing: ComicMetadata?,
    ): List<MetadataFieldDiff> {
        val incoming =
            MetadataApplier.buildComicMetadata(
                series,
                item.copy(lockedFields = emptySet()),
                existing,
            )
        val locked = item.lockedFields
        val volumeLocked = MetadataField.Volume in locked
        val volumeNotApplicable = item.applySeriesOnly

        return listOf(
            diffOf(
                MetadataField.Series,
                existing?.series,
                incoming.series,
                locked = MetadataField.Series in locked,
            ),
            diffOf(
                MetadataField.Volume,
                existing?.volume?.toString(),
                incoming.volume?.toString(),
                locked = volumeLocked,
                notApplicable = volumeNotApplicable,
            ),
            diffOf(
                MetadataField.IssueNumber,
                existing?.issueNumber?.toString(),
                incoming.issueNumber?.toString(),
                locked = volumeLocked,
                notApplicable = volumeNotApplicable,
            ),
            diffOf(
                MetadataField.Summary,
                existing?.summary,
                incoming.summary,
                locked = MetadataField.Summary in locked,
            ),
            diffOf(
                MetadataField.Writer,
                existing?.writer,
                incoming.writer,
                locked = MetadataField.Writer in locked,
            ),
            diffOf(
                MetadataField.Penciller,
                existing?.penciller,
                incoming.penciller,
                locked = MetadataField.Penciller in locked,
            ),
            diffOf(
                MetadataField.Genre,
                existing?.genre,
                incoming.genre,
                locked = MetadataField.Genre in locked,
            ),
            diffOf(
                MetadataField.Year,
                existing?.year?.toString(),
                incoming.year?.toString(),
                locked = MetadataField.Year in locked,
            ),
        )
    }

    private fun diffOf(
        field: MetadataField,
        current: String?,
        incoming: String?,
        locked: Boolean,
        notApplicable: Boolean = false,
    ): MetadataFieldDiff {
        val status =
            when {
                notApplicable -> DiffFieldStatus.NotApplicable
                locked -> DiffFieldStatus.Locked
                current == incoming -> DiffFieldStatus.Unchanged
                else -> DiffFieldStatus.Changed
            }
        return MetadataFieldDiff(field, current, incoming, status)
    }
}
