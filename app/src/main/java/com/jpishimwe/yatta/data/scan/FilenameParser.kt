package com.jpishimwe.yatta.data.scan

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts a series name and optional issue number from a comic filename using regex heuristics.
 * Pure Kotlin — no Android dependency.
 *
 * Handles patterns like:
 *   "Batman - Volume 1 #001 (1998).cbz" → ("Batman", 1.0)
 *   "Amazing Spider-Man v1 #023.cbz"    → ("Amazing Spider-Man", 23.0)
 *   "Detective Comics 027 (1939).cbz"   → ("Detective Comics", 27.0)
 *   "Standalone.cbz"                    → ("Standalone", null)
 */
@Singleton
class FilenameParser
    @Inject
    constructor() {
        fun parse(filename: String): Pair<String, Float?> {
            var name = filename.substringBeforeLast('.')
            var issueNumber: Float? = null

            // Strip trailing year like (2023) or [2023]
            name = YEAR_SUFFIX.replace(name, "").trim()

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
            val YEAR_SUFFIX = Regex("""\s*[(\[]\d{4}[)\]]\s*$""")

            val ISSUE_PATTERNS =
                listOf(
                    // "- Issue 023" or "- Issue 23.5"
                    Regex("""(?i)\s*[-–]\s*issue\s+(\d+(?:\.\d+)?)\s*$"""),
                    // "v01 #023" or "v1 #23.5" — volume + issue
                    Regex("""(?i)\s+v\d+\s+#(\d+(?:\.\d+)?)\s*$"""),
                    // "#023" or "#23.5"
                    Regex("""(?i)\s+#(\d+(?:\.\d+)?)\s*$"""),
                    // "V01(GroupName)", "Vol.03", "v1.5" — volume as issue, optional trailing group tag
                    Regex("""(?i)\s+v(?:ol\.?\s*)?(\d+(?:\.\d+)?)(?:\s*\([^)]*\))?\s*$"""),
                    // bare " 023" or " 023.5" at end
                    Regex("""(?i)\s+0*(\d{1,4}(?:\.\d+)?)\s*$"""),
                )
        }
    }
