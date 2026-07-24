package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.data.metadata.match.EditionDetector
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.ParsedComicName
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ComicNameParser
    @Inject
    constructor() {
        fun parse(filename: String): ParsedComicName {
            val rawName = filename.substringBeforeLast('.')

            // 1. Detect edition if present
            val edition = EditionDetector.detect(rawName)

            // 2. Extract year (YYYY) if present in parens or brackets
            var year: Int? = null
            YEAR_REGEX.find(rawName)?.let { match ->
                year = match.groupValues[1].toIntOrNull()
            }

            // 3. Strip trailing tag groups
            var name = TRAILING_TAGS.replace(rawName, "").trim()

            var number: Float? = null
            var numberKind = NumberKind.Unknown

            // 4. Match unit & number pattern
            for ((pattern, kind) in NUMBER_PATTERNS) {
                val match = pattern.find(name) ?: continue
                number = match.groupValues[1].toFloatOrNull()
                numberKind = kind
                name = name.substring(0, match.range.first)
                break
            }

            // Fallback: (v01) in parens
            if (number == null) {
                VOLUME_IN_PARENS.find(name)?.let { match ->
                    number = match.groupValues[1].toFloatOrNull()
                    numberKind = NumberKind.Volume
                    name = name.substring(0, match.range.first)
                }
            }

            // Fallback: volume mid-string
            if (number == null) {
                VOLUME_MID_STRING.find(name)?.let { match ->
                    number = match.groupValues[1].toFloatOrNull()
                    numberKind = NumberKind.Volume
                    name = name.substring(0, match.range.first)
                }
            }

            // Strip chapter range suffix if any
            if (number != null) {
                name = CHAPTER_RANGE_SUFFIX.replace(name, "")
            }

            name = name.trimEnd('-', '–', '—', '_', ' ', '\t', ',').trim()

            val series = name.ifEmpty { filename.substringBeforeLast('.') }

            return ParsedComicName(
                series = series,
                number = number,
                numberKind =
                    if (number != null &&
                        numberKind == NumberKind.Unknown
                    ) {
                        NumberKind.Issue
                    } else {
                        numberKind
                    },
                year = year,
                edition = edition,
            )
        }

        private companion object {
            val YEAR_REGEX = Regex("""(?i)[(\[]([12]\d{3})[)\]]""")

            val TRAILING_TAGS =
                Regex("""(\s*(?:\((?!v(?:ol)?[._]?\s*\d+(?:\.\d+)?\s*\))[^)]*\)|\[[^\]]*\]))+$""")

            val VOLUME_IN_PARENS = Regex("""(?i)\s*\(v(?:ol)?[._]?\s*(\d+(?:\.\d+)?)\)\s*$""")

            val VOLUME_MID_STRING =
                Regex("""(?i)\s+v(?:ol)?[._]?\s*(\d{1,3}(?:\.\d+)?)(?=[\s\-–]|$)""")

            val CHAPTER_RANGE_SUFFIX = Regex("""(?i)\s*[-–]\s*c\d+[-\w]*\s*$""")

            val NUMBER_PATTERNS =
                listOf(
                    Regex("""(?i)\s*[-–]\s*issue\s+(\d+(?:\.\d+)?)\s*$""") to NumberKind.Issue,
                    Regex("""(?i)\s*[-–]\s*chapter\s+(\d+(?:\.\d+)?)\s*$""") to NumberKind.Chapter,
                    Regex("""(?i)\s+v\d+\s+#(\d+(?:\.\d+)?)\s*$""") to NumberKind.Issue,
                    Regex("""(?i)\s+#(\d+(?:\.\d+)?)\s*$""") to NumberKind.Issue,
                    Regex("""(?i)\s+ch\.?\s*(\d+(?:\.\d+)?)\s*$""") to NumberKind.Chapter,
                    Regex("""(?i)\s+v(?:ol)?[._]?\s*(\d+(?:\.\d+)?)\s*$""") to NumberKind.Volume,
                    Regex("""(?i)\s+tome\s+(\d+(?:\.\d+)?)\s*$""") to NumberKind.Tome,
                    Regex("""(?i)\s+book\s+(\d+(?:\.\d+)?)\s*$""") to NumberKind.Book,
                    Regex("""(?i)\s+part\s+(\d+(?:\.\d+)?)\s*$""") to NumberKind.Part,
                    Regex("""(?i)\s+0*(\d{1,4}(?:\.\d+)?)\s*$""") to NumberKind.Issue,
                )
        }
    }
