package com.jpishimwe.yatta.model

object ComicDisplayName {
    fun label(
        comic: Comic,
        seriesName: String?,
        originalLanguage: String? = null,
        readingDirection: ReadingDirection? = null,
    ): String {
        val rawTitle = comic.title
        val cleanedTitle = if (rawTitle != null) stripExtension(rawTitle) else null
        val sName = seriesName ?: comic.seriesName

        if (rawTitle != null && !cleanedTitle.isNullOrBlank() && !isRestatement(rawTitle, sName)) {
            return cleanedTitle
        }

        val parsed =
            ParsedComicName(
                series = sName ?: "",
                number = comic.issueNumber,
                numberKind = comic.numberKind ?: NumberKind.Unknown,
                year = comic.year,
                edition = comic.edition,
            )

        val medium =
            MediumDetector.detect(
                originalLanguage = originalLanguage,
                readingDirection = readingDirection,
                parsedName = parsed,
            )

        if (sName != null && comic.issueNumber != null) {
            val formattedUnit =
                ComicNameFormatter
                    .canonical(
                        parsed.copy(series = ""),
                        medium,
                    ).trim()
            return "$sName — $formattedUnit"
        }

        val canonical = ComicNameFormatter.canonical(parsed, medium)
        return sName ?: cleanedTitle ?: (if (canonical.isNotBlank()) canonical else null)
            ?: "Issue ?"
    }

    fun formatIssueNumber(issueNum: Float): String = ComicNameFormatter.formatNumber(issueNum, 2)

    private fun stripExtension(title: String): String {
        val dotIndex = title.lastIndexOf('.')
        if (dotIndex != -1 && dotIndex > title.length - 6) {
            val ext = title.substring(dotIndex + 1).lowercase()
            val standardExts = setOf("cbz", "zip", "cbr", "rar", "cb7", "7z", "cbt", "tar", "pdf")
            if (ext in standardExts) {
                return title.substring(0, dotIndex)
            }
        }
        return title
    }

    private val PAREN_CONTENT = Regex("""\([^\)]*\)""")
    private val BRACKET_CONTENT = Regex("""\[[^\]]*\]""")

    /**
     * A raw title is a "restatement" (safe to replace with the clean canonical label) if, once
     * series name / tag noise / marker words are stripped, nothing but a bare number is left.
     *
     * Three shapes this used to miss, all real filenames: a chapter-range fused directly to digits
     * (`c001-004`, no space — only `v` had fused-digit handling); a bare decorative qualifier
     * outside any `()`/`[]` wrapper (`Air Gear Omnibus v01...` — "Omnibus" wasn't a stripped
     * keyword); and a series name that itself contains parenthetical content (`20th Century Boys
     * (The Perfect Edition)` — `ComicNameParser` only strips leading/trailing tag groups, so a
     * mid-string qualifier like this stays folded into the series name). The third one used to be
     * silently unfixable: `cleaned` had its own parens stripped before the series-name match ran,
     * but `seriesName` was compared raw, so a series name containing `(...)` could never match what
     * was left in `cleaned` — the prefix-strip quietly no-opped and the entire raw title leaked
     * through. All three left the raw filename visible in the UI instead of a clean label.
     */
    private fun isRestatement(
        title: String,
        seriesName: String?,
    ): Boolean {
        var cleaned = stripExtension(title).trim()

        cleaned = PAREN_CONTENT.replace(cleaned, " ")
        cleaned = BRACKET_CONTENT.replace(cleaned, " ")

        if (seriesName != null) {
            val seriesLower =
                BRACKET_CONTENT
                    .replace(PAREN_CONTENT.replace(seriesName.trim(), " "), " ")
                    .trim()
                    .lowercase()
            val titleLower = cleaned.lowercase().trim()
            if (seriesLower.isNotEmpty() && titleLower.startsWith(seriesLower)) {
                cleaned = cleaned.substring(titleLower.indexOf(seriesLower) + seriesLower.length)
            } else if (seriesLower.isNotEmpty() && titleLower.endsWith(seriesLower)) {
                cleaned = cleaned.substring(0, cleaned.length - seriesLower.length)
            }
        }

        // Bare edition/omnibus qualifiers ("Omnibus", "Deluxe Edition") outside any ()/[] wrapper
        // are decoration, not distinguishing content — same list EditionDetector uses to decide
        // whether a release is a repackaged edition.
        cleaned = OMNIBUS_QUALIFIER_PATTERN.replace(cleaned, " ")

        cleaned = cleaned.replace(Regex("""[-–—,_:.#\(\)\[\]/\\#]"""), " ")

        val keywords =
            listOf("volume", "vol", "tome", "chapter", "ch", "issue", "book", "part", "v")
        var temp = cleaned.lowercase()
        for (kw in keywords) {
            temp = temp.replace(Regex("\\b$kw\\b"), "")
        }
        // Bare marker letters fused directly to a number (v01, c001, t01) — the same shapes
        // ComicNameParser recognizes as volume/chapter/tome prefixes.
        for (letter in listOf("v", "c", "t")) {
            temp = temp.replace(Regex("\\b$letter(?=\\d)"), "")
        }

        val remainingNoWhitespace = temp.replace(Regex("\\s+"), "")
        return remainingNoWhitespace.isEmpty() ||
            remainingNoWhitespace.matches(Regex("""\d+(?:\.\d+)?"""))
    }
}
