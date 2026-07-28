package com.jpishimwe.yatta.model

/**
 * The number the hero marquee ghosts behind its title — `VOL 11`, `CH 42`, `#7`. [kind] decides the
 * qualifier ([NumberKind.Unknown] means "no numeral at all"); [value] is the raw issue number, kept
 * as a `Float` because half-numbers are real (`Vol 4.5`).
 */
data class HeroNumeral(
    val kind: NumberKind,
    val value: Float,
)

/**
 * The one branch behind everything the hero shows. A hero is either a single tome you are mid-way
 * through or a whole series; every visible property falls out of that choice, so the marquee itself
 * carries no `when`.
 *
 * [sharedElementKey] is what the subject *would* register as, not a promise that it does — the call
 * site decides whether to pass it to `YattaHero`, because two live sources for one key is undefined
 * behaviour (motion-grounding §1) and the library screen shows its series in the grid below the
 * hero. See `YattaHero`'s own parameter.
 */
sealed interface HeroSubject {
    val coverPath: String?
    val title: String
    val numeral: HeroNumeral?
    val metadata: SeriesMetadata?
    val sharedElementKey: String

    /** The comic the primary action opens, if there is one. */
    val target: ComicWithProgress?

    data class Tome(
        val comic: ComicWithProgress,
        override val metadata: SeriesMetadata? = null,
    ) : HeroSubject {
        override val coverPath: String? get() = comic.comic.coverThumbPath

        /**
         * The *series* name, not the volume's own label: the marquee sets one name at poster scale
         * and lets the numeral say which volume it is, so repeating "Vol. 11" in the title would
         * restate the digits behind it. Falls back to the display label (which strips extensions
         * and drops titles that merely restate the series — [ComicDisplayName]) for the loose files
         * that have no series name at all.
         */
        override val title: String
            get() = comic.comic.seriesName ?: ComicDisplayName.label(comic.comic, null)

        override val numeral: HeroNumeral?
            get() =
                comic.comic.issueNumber?.let {
                    HeroNumeral(comic.comic.numberKind ?: NumberKind.Unknown, it)
                }

        override val sharedElementKey: String get() = "comic-cover-${comic.comic.comicHash}"
        override val target: ComicWithProgress get() = comic
    }

    data class Collection(
        val series: Series,
        val next: ComicWithProgress?,
        override val metadata: SeriesMetadata? = null,
    ) : HeroSubject {
        override val coverPath: String? get() = next?.comic?.coverThumbPath ?: series.coverThumbPath
        override val title: String get() = series.name

        /**
         * The volume the primary button opens, so "the number shown" and "the volume the button
         * opens" can never disagree.
         */
        override val numeral: HeroNumeral?
            get() =
                next?.comic?.issueNumber?.let {
                    HeroNumeral(next.comic.numberKind ?: NumberKind.Unknown, it)
                }

        override val sharedElementKey: String get() = "series-cover-${series.id}"
        override val target: ComicWithProgress? get() = next
    }
}

/** Which fallback rung produced a [HeroSubjects] — the library grid suppresses the rail it duplicates. */
enum class HeroKind { ContinueReading, RecentlyAdded, Library }

/** A hero's pages plus the rung they came from. One subject means no dots and no auto-advance. */
data class HeroSubjects(
    val subjects: List<HeroSubject>,
    val kind: HeroKind,
) {
    /** The series whose `fetched_json` the hero needs — at most one per page, deduped. */
    fun seriesIds(): List<Long> =
        subjects
            .map { subject ->
                when (subject) {
                    is HeroSubject.Tome -> subject.comic.comic.seriesId
                    is HeroSubject.Collection -> subject.series.id
                }
            }.distinct()

    /**
     * Layers decoded metadata onto already-resolved subjects. Kept separate from selection so the
     * fallback chain runs exactly once per emission and the (suspending) decode happens in between,
     * rather than selecting twice around it.
     */
    fun withMetadata(metadata: Map<Long, SeriesMetadata?>): HeroSubjects =
        copy(
            subjects =
                subjects.map { subject ->
                    when (subject) {
                        is HeroSubject.Tome ->
                            subject.copy(metadata = metadata[subject.comic.comic.seriesId])
                        is HeroSubject.Collection ->
                            subject.copy(metadata = metadata[subject.series.id])
                    }
                },
        )
}
