package com.jpishimwe.yatta.data.metadata

/**
 * Cleans a filename-derived series name into a query MangaDex's `title` search can actually match.
 *
 * The search seed is the parsed `Series.name`, which for un-tagged personal collections keeps
 * **edition/format qualifiers** ("Deluxe Edition", "Omnibus", "Perfect Edition", "Digital", …) and
 * stray volume/issue tokens. MangaDex indexes the *base* title, so those qualifiers are the main
 * reason a search "doesn't reliably find the series" — `"Berserk Deluxe Edition"` returns nothing
 * while `"Berserk"` matches immediately.
 *
 * Deliberately conservative: it strips a known qualifier vocabulary and trailing volume/number
 * tokens, then collapses separators. It does **not** try to guess the real title — the query stays
 * editable in the UI, so anything over-trimmed is one keystroke from being fixed.
 */
object SeriesQueryNormalizer {
    fun normalize(raw: String): String {
        var s = raw.trim()

        // Drop any leftover bracket/paren groups the filename parser didn't ((2016), [VIZ], …).
        s = BRACKET_GROUPS.replace(s, " ")

        // Strip edition/format qualifier words/phrases anywhere in the string.
        s = QUALIFIERS.replace(s, " ")

        // Strip a trailing volume/issue token: "v05", "Vol. 3", "Volume 2", "#12", "- 07".
        s = TRAILING_NUMBER_TOKEN.replace(s, " ")

        // Collapse separators and whitespace, then trim dangling whitespace + punctuation
        // together (a lone "Berserk -" left after stripping a suffix must trim to "Berserk").
        s = s.replace(SEPARATORS, " ").replace(MULTI_SPACE, " ")
        s = s.trim { it.isWhitespace() || it in TRIM_CHARS }

        return s.ifBlank { raw.trim() }
    }

    private val BRACKET_GROUPS = Regex("""[(\[][^)\]]*[)\]]""")

    // Whole-word/phrase qualifiers, longest phrases first so "Deluxe Edition" wins over "Edition".
    private val QUALIFIERS =
        Regex(
            "(?i)\\b(?:" +
                "deluxe edition|perfect edition|complete edition|complete collection|" +
                "collector'?s edition|ultimate edition|definitive edition|special edition|" +
                "anniversary edition|final edition|kanzenban|omnibus edition|" +
                "deluxe|omnibus|kanzenban|hardcover|paperback|tpb|box ?set|" +
                "full colou?r|in colou?r|colou?red|colou?r edition|" +
                "digital|remastered|uncensored|official|collection|edition|" +
                "the manga|manga" +
                ")\\b",
        )

    private val TRAILING_NUMBER_TOKEN =
        Regex(
            """(?i)\s*(?:[-–—:]\s*)?(?:v(?:ol(?:ume)?)?[.\s_]*|tome\s+|book\s+|#)?0*\d{1,4}(?:\.\d+)?\s*$""",
        )

    private val SEPARATORS = Regex("""[_]+""")
    private val MULTI_SPACE = Regex("""\s{2,}""")
    private const val TRIM_CHARS = "-–—:,."
}
