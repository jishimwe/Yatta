package com.jpishimwe.yatta.model

object MediumDetector {
    fun detect(
        originalLanguage: String? = null,
        readingDirection: ReadingDirection? = null,
        parsedName: ParsedComicName? = null,
    ): Medium {
        // 1. Check originalLanguage if available
        if (originalLanguage != null) {
            when (originalLanguage.lowercase()) {
                "ja", "ko", "zh" -> return Medium.Manga
                "fr", "nl" -> return Medium.BD
                "en" -> return Medium.Comic
            }
        }

        // 2. Check readingDirection
        if (readingDirection == ReadingDirection.Rtl) {
            return Medium.Manga
        }

        // 3. Unmatched / filename heuristics
        if (parsedName != null) {
            if (parsedName.numberKind == NumberKind.Tome) {
                return Medium.BD
            }
            // No `year == null` guard here: `year` is now backfilled on rescan (see
            // `LibraryScanWorker`), and a populated year must not reclassify a volume-numbered
            // release out of Manga — this rule stays keyed on `numberKind` alone.
            if (parsedName.numberKind == NumberKind.Volume) {
                return Medium.Manga
            }
            if (parsedName.numberKind == NumberKind.Issue && parsedName.year != null) {
                return Medium.Comic
            }
        }

        return Medium.Unknown
    }
}
