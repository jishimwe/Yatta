package com.jpishimwe.yatta.data.metadata.match

import com.jpishimwe.yatta.model.OMNIBUS_QUALIFIER_PATTERN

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
    fun detect(name: String): String? = OMNIBUS_QUALIFIER_PATTERN.find(name)?.value?.trim()
}
