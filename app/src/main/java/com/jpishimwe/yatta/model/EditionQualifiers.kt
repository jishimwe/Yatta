package com.jpishimwe.yatta.model

/**
 * Omnibus-type qualifiers that repackage multiple volumes into one (e.g. "Deluxe Edition",
 * "Omnibus", "3-in-1") — cosmetic-only qualifiers that leave the volume count unchanged
 * ("Digital", "Colored", "Remastered") are deliberately excluded. Shared between
 * `EditionDetector` (data/metadata/match, flags a series as edition-shifted so a match doesn't
 * apply a provider's incompatible volume numbers) and [ComicDisplayName] (treats a bare qualifier
 * as decoration, not distinguishing title content, when deciding whether a raw title is just the
 * series/volume restated).
 *
 * Longest phrases first so "Deluxe Edition" matches before a bare "Edition".
 */
val OMNIBUS_QUALIFIER_PATTERN =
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
