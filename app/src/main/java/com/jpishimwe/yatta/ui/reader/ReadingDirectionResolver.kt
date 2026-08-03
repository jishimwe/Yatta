package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.model.ReadingDirection

/**
 * Which rung of the direction chain (see [resolveReadingDirection]) supplied the reader's current
 * direction. VM-private bookkeeping — `ReaderViewModel` uses it to decide whether a late-arriving
 * `ComicInfo.xml` direction is still allowed to apply.
 */
enum class DirectionOrigin { Pinned, Series, ComicInfo, AppDefault }

/** The resolved reading direction, paired with which rung produced it. */
data class ResolvedDirection(
    val direction: ReadingDirection,
    val origin: DirectionOrigin,
)

/**
 * Resolves the reader's reading direction from a four-rung precedence chain:
 *
 * ```
 * pinned per-comic pick  >  series.reading_direction  >  ComicInfo.xml Manga=  >  app default
 * ```
 *
 * - [pinned] is the per-comic direction **only when it was an explicit user pick** — the caller
 *   must pass `null` here for a direction that merely rode along with saved page progress. A
 *   persisted-but-unpinned direction is not an input to this function at all: `ReadProgressEntity`'s
 *   `direction` column is non-null, `persistSettings()` writes it on every page turn, and
 *   `LibraryRepository.markComicRead()` fabricates `Ltr` for a comic with no prior progress — none
 *   of those are a user choosing a direction, so none of them may win here. Without this gate the
 *   chain degenerates to "whatever was last saved", which is the reported bug: a junk `Ltr` shadows
 *   every rung below it for almost every comic the user has ever opened.
 * - [series] is `series.reading_direction`, written by the MangaDex write-back.
 * - [source] is `ComicInfo.xml`'s `Manga=` tag for this specific file.
 * - [appDefault] is the app-wide default reading direction and is always non-null, so this function
 *   always produces a result.
 *
 * **Series outranks `ComicInfo.xml`.** `ComicInfo.xml` is per-file and, by a pure specificity
 * argument, could outrank a per-series value — but the series direction is one indexed Room read
 * available before the first page paints, while `ComicInfo.xml` costs an archive-entry read and an
 * XML parse and can only be applied after the pager has already drawn. Putting `ComicInfo` above
 * series would mean either delaying the first page or visibly flipping the pager once the file's own
 * value arrives. A user who disagrees has an escape hatch: flipping direction in the reader chrome
 * pins it at rung 1, which outranks everything including the series.
 */
fun resolveReadingDirection(
    pinned: ReadingDirection?,
    series: ReadingDirection?,
    source: ReadingDirection?,
    appDefault: ReadingDirection,
): ResolvedDirection =
    when {
        pinned != null -> ResolvedDirection(pinned, DirectionOrigin.Pinned)
        series != null -> ResolvedDirection(series, DirectionOrigin.Series)
        source != null -> ResolvedDirection(source, DirectionOrigin.ComicInfo)
        else -> ResolvedDirection(appDefault, DirectionOrigin.AppDefault)
    }
