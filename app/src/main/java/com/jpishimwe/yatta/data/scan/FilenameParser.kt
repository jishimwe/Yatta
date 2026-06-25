package com.jpishimwe.yatta.data.scan

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts a series name and optional issue/volume number from a comic filename.
 * Pure Kotlin — no Android dependency.
 *
 * Examples:
 *   "Air Gear Omnibus v05 (2016) (Digital) (ED).cbz"       → ("Air Gear Omnibus", 5.0)
 *   "Monster v06 - Perfect Edition.cbz"                    → ("Monster", 6.0)
 *   "Monster v08 - Perfect Edition [VIZ] (21 Apr 2016).cbz"→ ("Monster", 8.0)
 *   "Claymore - c001-004 (v01) [Digital] [VIZ Media].cbz"  → ("Claymore", 1.0)
 *   "Slam Dunk, v01 [1991] [Tensai Manga Project].cbz"     → ("Slam Dunk", 1.0)
 *   "Amazing Spider-Man v1 #023.cbz"                       → ("Amazing Spider-Man", 23.0)
 *   "Detective Comics 027 (1939).cbz"                      → ("Detective Comics", 27.0)
 *   "One Piece - Chapter 001 [HD].cbz"                     → ("One Piece", 1.0)
 *   "Bleach ch.001 (HQ).cbz"                               → ("Bleach", 1.0)
 *   "Vinland Saga Tome 27 (2023) [Digital].cbz"            → ("Vinland Saga", 27.0)
 *   "Standalone.cbz"                                       → ("Standalone", null)
 *
 * Algorithm:
 *   1. Strip all trailing (…) / […] tag groups, but preserve clean volume specs like (v01).
 *   2. Try end-of-string patterns (most reliable).
 *   3. Fallback: (v01) in parens — occurs after chapter ranges like "- c001-004".
 *   4. Fallback: volume mid-string — "vNN" followed by a subtitle or dash.
 *   5. Strip chapter-range annotation left after volume extraction: "- c001-004".
 *   6. Trim trailing separators.
 */
@Singleton
class FilenameParser
    @Inject
    constructor() {
        fun parse(filename: String): Pair<String, Float?> {
            var name = filename.substringBeforeLast('.')
            var issueNumber: Float? = null

            // Step 1 — strip trailing tag groups but keep clean volume specs like (v01), (Vol.3)
            name = TRAILING_TAGS.replace(name, "").trim()

            // Step 2 — try end-of-string patterns in priority order
            for (pattern in ISSUE_PATTERNS) {
                val match = pattern.find(name) ?: continue
                issueNumber = match.groupValues[1].toFloatOrNull()
                name = name.substring(0, match.range.first)
                break
            }

            // Step 3 — fallback: (v01) in parens, remaining after a chapter-range prefix
            if (issueNumber == null) {
                VOLUME_IN_PARENS.find(name)?.let { match ->
                    issueNumber = match.groupValues[1].toFloatOrNull()
                    name = name.substring(0, match.range.first)
                }
            }

            // Step 4 — fallback: volume mid-string, e.g. "Monster v06 - Perfect Edition"
            if (issueNumber == null) {
                VOLUME_MID_STRING.find(name)?.let { match ->
                    issueNumber = match.groupValues[1].toFloatOrNull()
                    name = name.substring(0, match.range.first)
                }
            }

            // Step 5 — strip chapter-range annotation left after volume extraction
            if (issueNumber != null) {
                name = CHAPTER_RANGE_SUFFIX.replace(name, "")
            }

            // Step 6 — clean trailing separators/noise
            name = name.trimEnd('-', '–', '—', '_', ' ', '\t', ',').trim()

            return name.ifEmpty { filename.substringBeforeLast('.') } to issueNumber
        }

        private companion object {
            // Strips trailing (…) and […] tag groups, but NOT clean volume specs like (v01),
            // (Vol.3), (v_02). The negative lookahead checks that the paren content is not a
            // bare "vNN" or "Vol.NN" with nothing else inside.
            val TRAILING_TAGS =
                Regex("""(\s*(?:\((?!v(?:ol)?[._]?\s*\d+(?:\.\d+)?\s*\))[^)]*\)|\[[^\]]*\]))+$""")

            // "(v01)", "(Vol.3)", "(v_02)" — volume number in parens after a chapter range.
            val VOLUME_IN_PARENS = Regex("""(?i)\s*\(v(?:ol)?[._]?\s*(\d+(?:\.\d+)?)\)\s*$""")

            // Volume mid-string with subtitle following: "Monster v06 - Perfect Edition".
            // Lookahead ensures we stop at whitespace, dash, or end — not mid-word.
            val VOLUME_MID_STRING =
                Regex("""(?i)\s+v(?:ol)?[._]?\s*(\d{1,3}(?:\.\d+)?)(?=[\s\-–]|$)""")

            // Chapter-range annotation to strip after volume extraction: "- c001-004", "- c074-077x2".
            val CHAPTER_RANGE_SUFFIX = Regex("""(?i)\s*[-–]\s*c\d+[-\w]*\s*$""")

            val ISSUE_PATTERNS =
                listOf(
                    // "- Issue 023" or "- Chapter 023" (explicit keyword)
                    Regex("""(?i)\s*[-–]\s*(?:issue|chapter)\s+(\d+(?:\.\d+)?)\s*$"""),
                    // "v01 #023" — volume + chapter number
                    Regex("""(?i)\s+v\d+\s+#(\d+(?:\.\d+)?)\s*$"""),
                    // "#023"
                    Regex("""(?i)\s+#(\d+(?:\.\d+)?)\s*$"""),
                    // "ch.023", "ch023", "ch 023"
                    Regex("""(?i)\s+ch\.?\s*(\d+(?:\.\d+)?)\s*$"""),
                    // "v01", "v_01", "Vol.03", "Vol_03", "Tome 5", "Book 2", "Part 3"
                    Regex(
                        """(?i)\s+(?:v(?:ol)?[._]?\s*|tome\s+|book\s+|part\s+)(\d+(?:\.\d+)?)\s*$""",
                    ),
                    // bare " 023" at end (least specific — last resort)
                    Regex("""(?i)\s+0*(\d{1,4}(?:\.\d+)?)\s*$"""),
                )
        }
    }
