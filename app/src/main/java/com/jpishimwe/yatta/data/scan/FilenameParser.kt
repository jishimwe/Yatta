package com.jpishimwe.yatta.data.scan

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts a series name and optional issue number from a comic filename using regex heuristics.
 * Pure Kotlin — no Android dependency.
 *
 * Handles patterns like:
 *   "Air Gear Omnibus v05 (2016) (Digital) (ED).cbz" → ("Air Gear Omnibus", 5.0)
 *   "Batman - Volume 1 #001 (1998).cbz"              → ("Batman", 1.0)
 *   "Amazing Spider-Man v1 #023.cbz"                 → ("Amazing Spider-Man", 23.0)
 *   "Detective Comics 027 (1939).cbz"                → ("Detective Comics", 27.0)
 *   "One Piece - Chapter 001 [HD].cbz"               → ("One Piece", 1.0)
 *   "Vinland Saga Tome 27 (2023).cbz"                → ("Vinland Saga", 27.0)
 *   "Bleach ch.001 (HQ).cbz"                         → ("Bleach", 1.0)
 *   "Standalone.cbz"                                 → ("Standalone", null)
 *
 * Pre-processing: all trailing parenthetical/bracket tag groups — (2016), [Digital], (ED) — are
 * stripped before pattern matching, so patterns never need to consume them.
 */
@Singleton
class FilenameParser
    @Inject
    constructor() {
        fun parse(filename: String): Pair<String, Float?> {
            var name = filename.substringBeforeLast('.')
            var issueNumber: Float? = null

            // Strip all trailing tag groups: (2016), [Digital], (Shadowcat-Empire), [ED], etc.
            name = TRAILING_TAGS.replace(name, "").trim()

            // Try each pattern in priority order; stop on first match
            for (pattern in ISSUE_PATTERNS) {
                val match = pattern.find(name) ?: continue
                issueNumber = match.groupValues[1].toFloatOrNull()
                name = name.substring(0, match.range.first)
                break
            }

            // Clean trailing separators/noise
            name = name.trimEnd('-', '–', '—', '_', ' ', '\t', ',').trim()

            return name.ifEmpty { filename.substringBeforeLast('.') } to issueNumber
        }

        private companion object {
            // All trailing parenthetical/bracket groups, consumed greedily from the right.
            // Handles mixed: "v05 (2016) [Digital] (ED)" → strips "(2016) [Digital] (ED)"
            val TRAILING_TAGS = Regex("""(\s*(?:\([^)]*\)|\[[^\]]*\]))+$""")

            val ISSUE_PATTERNS =
                listOf(
                    // "- Issue 023" or "- Chapter 023" (explicit keyword)
                    Regex("""(?i)\s*[-–]\s*(?:issue|chapter)\s+(\d+(?:\.\d+)?)\s*$"""),
                    // "v01 #023" — volume + chapter number
                    Regex("""(?i)\s+v\d+\s+#(\d+(?:\.\d+)?)\s*$"""),
                    // "#023"
                    Regex("""(?i)\s+#(\d+(?:\.\d+)?)\s*$"""),
                    // "ch.023", "ch023", "ch 023" (chapter shorthand, common in manga rips)
                    Regex("""(?i)\s+ch\.?\s*(\d+(?:\.\d+)?)\s*$"""),
                    // "v01", "v_01", "Vol.03", "Vol_03", "Tome 5", "Book 2", "Part 3"
                    Regex("""(?i)\s+(?:v(?:ol)?[._]?\s*|tome\s+|book\s+|part\s+)(\d+(?:\.\d+)?)\s*$"""),
                    // bare " 023" at end (least specific — last resort)
                    Regex("""(?i)\s+0*(\d{1,4}(?:\.\d+)?)\s*$"""),
                )
        }
    }
