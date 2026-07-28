package com.jpishimwe.yatta.model

import com.jpishimwe.yatta.R

// The hero marquee's facts, extracted Compose-free so they can be unit-tested — the same split
// `seriesFacts` / `seriesFactsStrings` already uses: selection and ordering here, `stringResource`
// and pluralisation on the render side.

/**
 * The inline qualifier for a numeral, as a string resource id — `VOL`, `CH`, `#`.
 *
 * [NumberKind.Unknown] resolves to the neutral `#` rather than suppressing the numeral, which is a
 * deliberate reversal of the design exploration's "no numeral at all for Unknown". That decision
 * assumed Unknown is rare; on the first real device it was **every row in the library** — 329 of 329
 * with a null `number_kind`, because the scanner's unchanged-file fast path propagated the null that
 * pre-column rows were migrated in with (fixed alongside this, but only from the next rescan, and
 * genuinely unclassifiable filenames will always exist).
 *
 * The plan's objection was that "an unqualified number over cover art reads as noise" — `#` answers
 * that: the *number* is parsed and trusted, it is only its kind we decline to claim, and `#` says
 * exactly that. Suppressing it instead left the marquee with the hole where its subject should be.
 */
fun heroNumeralLabel(kind: NumberKind): Int =
    when (kind) {
        NumberKind.Volume -> R.string.hero_kind_volume
        NumberKind.Chapter -> R.string.hero_kind_chapter
        NumberKind.Issue -> R.string.hero_kind_issue
        NumberKind.Tome -> R.string.hero_kind_tome
        NumberKind.Book -> R.string.hero_kind_book
        NumberKind.Part -> R.string.hero_kind_part
        NumberKind.Unknown -> R.string.hero_kind_number
    }

/**
 * One slot of the hero's rotating fact line. Every variant is non-empty by construction —
 * [heroFactLines] drops any that would resolve to a blank string, so the rotation can never land on
 * an empty slot and leave the line missing for a dwell.
 */
sealed interface HeroFactLine {
    /** Where you are: `page 12 / 180` for a tome, `3 of 12 read` for a series. */
    data class Position(
        val read: Int,
        val total: Int,
        val isTome: Boolean,
    ) : HeroFactLine

    /** Author, and artist when it differs — already deduped and blank-stripped. */
    data class Creator(
        val names: List<String>,
    ) : HeroFactLine

    data class Details(
        val year: Int?,
        val demographic: String?,
        val status: String?,
    ) : HeroFactLine

    data class Genres(
        val genres: List<String>,
    ) : HeroFactLine
}

/** How many genres the line shows before it would start to wrap. */
private const val MAX_GENRES = 3

/**
 * The rotation, in order: where you are, then who made it, then what it is, then what it's about.
 * Position leads because it is the fact the hero exists to show; the metadata rungs only appear for
 * a matched series, so an unmatched one degrades to a single static line rather than empty rows.
 */
fun heroFactLines(subject: HeroSubject): List<HeroFactLine> {
    val lines = mutableListOf<HeroFactLine>()

    when (subject) {
        is HeroSubject.Tome -> {
            // A zero page count means the archive hasn't been opened yet — "page 3 of 0" is worse
            // than saying nothing, so the slot is dropped rather than rendered blank.
            val total = subject.comic.comic.pageCount
            if (total > 0) {
                lines.add(
                    HeroFactLine.Position(
                        read = subject.comic.progress?.page ?: 0,
                        total = total,
                        isTome = true,
                    ),
                )
            }
        }

        is HeroSubject.Collection -> {
            if (subject.series.comicCount > 0) {
                lines.add(
                    HeroFactLine.Position(
                        read = subject.series.completedCount,
                        total = subject.series.comicCount,
                        isTome = false,
                    ),
                )
            }
        }
    }

    val meta = subject.metadata ?: return lines

    val names =
        listOfNotNull(meta.author, meta.artist)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    if (names.isNotEmpty()) lines.add(HeroFactLine.Creator(names))

    val demographic = meta.demographic?.trim()?.takeIf { it.isNotEmpty() }
    val status = meta.status?.trim()?.takeIf { it.isNotEmpty() }
    if (meta.year != null || demographic != null || status != null) {
        lines.add(HeroFactLine.Details(meta.year, demographic, status))
    }

    val genres =
        meta.genres
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_GENRES)
    if (genres.isNotEmpty()) lines.add(HeroFactLine.Genres(genres))

    return lines
}
