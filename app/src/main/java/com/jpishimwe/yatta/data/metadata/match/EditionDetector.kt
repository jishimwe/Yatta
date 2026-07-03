package com.jpishimwe.yatta.data.metadata.match

/**
 * Detects whether a series name denotes a *republished edition* whose volume numbering differs from
 * the original that metadata providers index. MangaDex/MangaBaka/AniList store one volume structure
 * per work — almost always the original tankōbon (Berserk = 42 volumes) — and carry no per-edition
 * breakdown, so a Deluxe Edition (14 volumes, 3 originals each) cannot be matched onto it 1:1. When an
 * edition is detected the match flow keeps the user's own volume numbers instead of writing the
 * provider's incompatible ones (see `MetadataMatchViewModel`).
 *
 * Only *omnibus-type* qualifiers — ones that repackage multiple volumes into one — count. Cosmetic
 * qualifiers that leave the volume count unchanged ("Digital", "Colored", "Remastered") are
 * deliberately excluded, even though [SeriesQueryNormalizer] strips them from the search query.
 */
object EditionDetector {
    /** The matched qualifier as it appeared in [name] (e.g. "Deluxe Edition", "3-in-1"), or null. */
    fun detect(name: String): String? = OMNIBUS_QUALIFIER.find(name)?.value?.trim()

    // Longest phrases first so "Deluxe Edition" is matched over a bare "Edition".
    private val OMNIBUS_QUALIFIER =
        Regex(
            "(?i)\\b(?:" +
                "\\d+\\s*-?\\s*in\\s*-?\\s*1|" + // 3-in-1, 2 in 1 (VIZ omnibus)
                "deluxe edition|deluxe|" +
                "perfect edition|" +
                "complete edition|complete collection|" +
                "collector'?s edition|" +
                "ultimate edition|definitive edition|anniversary edition|" +
                "omnibus edition|omnibus|" +
                "box ?set|bind ?up|" +
                "kanzenban|aizouban|bunko(?:ban)?" +
                ")\\b",
        )
}
