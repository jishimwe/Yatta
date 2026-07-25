package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.data.metadata.match.EditionDetector
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.ParsedComicName
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Parses a comic filename into series / number / numberKind / year / edition.
 *
 * See `docs/features/comic-name-parser/comic-name-parser-plan.md` for the full filename-convention
 * corpus this is designed and tested against. Algorithm, in order:
 *
 * 1. Strip a leading run of `(...)`/`[...]` tag groups (scanlator/publisher noise — never a
 *    number marker).
 * 2. Strip trailing `(...)`/`[...]` tag groups one at a time, right to left, classifying each
 *    group's content (volume/chapter/tome/book/part/issue) before discarding it. A classified
 *    group is remembered as a "harvested" candidate; chapter/issue outrank volume/tome/book/part.
 * 3. Two-tier bare-pattern scan over what's left: chapter/issue-family patterns (Tier 1) are tried
 *    before volume/tome/book/part-family patterns (Tier 2), so a dual-marker filename (e.g.
 *    `c1094 (v106)`) resolves to the chapter as the authoritative number. A harvested chapter/issue
 *    candidate outranks Tier 2 outright; a harvested volume-family candidate is only used if Tier 2
 *    itself finds nothing. Exception: if the winning Tier 1 match is a *range* (`c001-004`,
 *    `001-005`) rather than a single number, a harvested volume/tome/book/part candidate wins
 *    instead — a range spans several chapters and can't identify one file the way a volume tag can
 *    (e.g. VIZ Media's `Claymore - c001-004 (v01) [Digital] [VIZ Media].cbz` bundles 4 chapters per
 *    volume; `v01` identifies the release, the range's start `c001` does not).
 * 4. Loosest fallback (Tier 3): a volume marker anywhere mid-string, then a bare trailing digit run.
 */
@Singleton
class ComicNameParser
    @Inject
    constructor() {
        fun parse(filename: String): ParsedComicName {
            val rawName = filename.substringBeforeLast('.')

            // 1. Detect edition if present (runs on the untouched raw name).
            val edition = EditionDetector.detect(rawName)

            // 2. Extract year (YYYY) if present in parens or brackets.
            var year: Int? = null
            YEAR_REGEX.find(rawName)?.let { match ->
                year = match.groupValues[1].toIntOrNull()
            }

            // 3. Strip leading tag groups.
            var name = LEADING_TAGS.replace(rawName, "")

            // 4. Strip trailing tag groups, harvesting a marker out of each group's content first.
            var harvested: Pair<Float, NumberKind>? = null
            var harvestedRank = Int.MAX_VALUE
            while (true) {
                val match = TRAILING_GROUP.find(name) ?: break
                val content = (match.groups[1]?.value ?: match.groups[2]?.value ?: "").trim()
                val classified = classifyGroupContent(content)
                if (classified != null) {
                    val rank = precedenceRank(classified.second)
                    if (rank < harvestedRank) {
                        harvested = classified
                        harvestedRank = rank
                    }
                }
                name = name.substring(0, match.range.first)
            }
            name = name.trim()
            val harvestedCandidate = harvested

            var number: Float? = null
            var numberKind = NumberKind.Unknown

            // 5. Tier 1: chapter/issue family, tried first.
            var tier1Matched = false
            var tier1Range = false
            for ((pattern, kind, isRange) in TIER1_PATTERNS) {
                val match = pattern.find(name) ?: continue
                number = match.groupValues[1].toFloatOrNull()
                numberKind = kind
                name = name.substring(0, match.range.first)
                tier1Matched = true
                tier1Range = isRange
                break
            }

            val rangeYieldsToHarvestedVolume =
                tier1Matched &&
                    tier1Range &&
                    harvestedCandidate != null &&
                    harvestedCandidate.second != NumberKind.Chapter &&
                    harvestedCandidate.second != NumberKind.Issue

            if (rangeYieldsToHarvestedVolume) {
                // A bare chapter/issue *range* spans several numbers, so it can't identify a single
                // file the way a harvested volume/tome/book/part tag can — the harvested marker wins
                // here even though a single bare chapter/issue normally outranks it.
                number = harvestedCandidate!!.first
                numberKind = harvestedCandidate.second
            } else if (tier1Matched) {
                // Strip dangling volume/tome/book/part residue, e.g. the "v100" left behind by
                // "One Piece v100 c1005" once Tier 1 has already claimed "c1005" as the chapter.
                name = TIER1_CLEANUP.replace(name, "")
            } else if (
                harvestedCandidate != null &&
                (
                    harvestedCandidate.second == NumberKind.Chapter ||
                        harvestedCandidate.second == NumberKind.Issue
                )
            ) {
                // A harvested chapter/issue marker outranks Tier 2 entirely.
                number = harvestedCandidate.first
                numberKind = harvestedCandidate.second
            } else {
                // 6. Tier 2: volume family, tried only if Tier 1 found nothing chapter/issue-shaped.
                var tier2Matched = false
                for ((pattern, kind) in TIER2_PATTERNS) {
                    val match = pattern.find(name) ?: continue
                    number = match.groupValues[1].toFloatOrNull()
                    numberKind = kind
                    name = name.substring(0, match.range.first)
                    tier2Matched = true
                    break
                }
                if (!tier2Matched && harvestedCandidate != null) {
                    number = harvestedCandidate.first
                    numberKind = harvestedCandidate.second
                }
            }

            // 7. Tier 3: loosest fallback — volume mid-string, then a bare trailing digit run.
            if (number == null) {
                VOLUME_MID_STRING.find(name)?.let { match ->
                    number = match.groupValues[1].toFloatOrNull()
                    numberKind = NumberKind.Volume
                    name = name.substring(0, match.range.first)
                }
            }
            if (number == null) {
                BARE_TRAILING_NUMBER.find(name)?.let { match ->
                    number = match.groupValues[1].toFloatOrNull()
                    numberKind = NumberKind.Issue
                    name = name.substring(0, match.range.first)
                }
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

            val LEADING_TAGS = Regex("""^(?:\s*(?:\([^)]*\)|\[[^\]]*\]))+\s*""")

            val TRAILING_GROUP = Regex("""\s*(?:\(([^)]*)\)|\[([^\]]*)\])\s*$""")

            // Marker shapes tried against a harvested tag group's trimmed content, via matchEntire.
            val GROUP_CLASSIFIERS =
                listOf(
                    Regex("""(?i)^v(?:ol(?:ume)?)?\.?\s*(\d+(?:\.\d+)?)$""") to NumberKind.Volume,
                    Regex("""(?i)^c(?:h(?:apter)?)?\.?\s*(\d+(?:\.\d+)?)$""") to NumberKind.Chapter,
                    Regex("""(?i)^t(?:ome)?\.?\s*(\d+(?:\.\d+)?)$""") to NumberKind.Tome,
                    Regex("""(?i)^#\s*(\d+(?:\.\d+)?)$""") to NumberKind.Issue,
                    Regex("""(?i)^issue\s+(\d+(?:\.\d+)?)$""") to NumberKind.Issue,
                    Regex("""(?i)^book\s+(\d+(?:\.\d+)?)$""") to NumberKind.Book,
                    Regex("""(?i)^part\s+(\d+(?:\.\d+)?)$""") to NumberKind.Part,
                )

            // Shared regex building blocks for the bare-pattern scan.
            const val SEP = """(?:[-–:]\s*|\s+)"""
            const val V_WORD = """v(?:ol(?:ume)?)?\.?\s*"""
            const val C_WORD = """c(?:h(?:apter)?)?\.?\s*"""
            const val T_WORD = """t(?:ome)?\.?\s*"""
            const val NUM = """0*(\d{1,4}(?:\.\d+)?)""" // capturing
            const val NUMB = """0*\d{1,4}(?:\.\d+)?""" // non-capturing sibling (range end)

            // Tier 1 (chapter/issue family), tried first, in this exact order. The third element
            // marks range patterns (span several numbers, not a single one) — see
            // `rangeYieldsToHarvestedVolume` above.
            val TIER1_PATTERNS =
                listOf(
                    // v\d+ #N — Western volume-year + issue, e.g. "Spider-Man v2021 #05".
                    Triple(Regex("""(?i)\s+v\d+\s+#$NUM\s*$"""), NumberKind.Issue, false),
                    // Chapter range: ch100-105, c001-c005.
                    Triple(
                        Regex("""(?i)$SEP$C_WORD$NUM\s*[-–]\s*(?:$C_WORD)?$NUMB\s*$"""),
                        NumberKind.Chapter,
                        true,
                    ),
                    // Webtoon SxxExx.
                    Triple(Regex("""(?i)\s+S\d{1,2}E$NUM\s*$"""), NumberKind.Chapter, false),
                    Triple(Regex("""(?i)${SEP}issue\s+$NUM\s*$"""), NumberKind.Issue, false),
                    Triple(
                        Regex("""(?i)$SEP(?:no|number)\.?\s*$NUM\s*$"""),
                        NumberKind.Issue,
                        false,
                    ),
                    Triple(Regex("""(?i)\s+#\s*$NUM\s*$"""), NumberKind.Issue, false),
                    // Unified c / ch / chapter, fused or spaced, e.g. c01, Ch01, Ch. 01, Chapter 1.
                    Triple(Regex("""(?i)$SEP$C_WORD$NUM\s*$"""), NumberKind.Chapter, false),
                    Triple(
                        Regex("""(?i)$SEP(?:episode|ep)\.?\s*$NUM\s*$"""),
                        NumberKind.Chapter,
                        false,
                    ),
                    // Bare numeric range: 001-005.
                    Triple(Regex("""(?i)\s+$NUM\s*[-–]\s*$NUMB\s*$"""), NumberKind.Issue, true),
                    // "NNN - Chapter Title" mid-string; the title text itself is discarded.
                    Triple(Regex("""(?i)\s+$NUM\s*[-–]\s+\S.*$"""), NumberKind.Issue, false),
                )

            // Cleanup-only: strips dangling Tier-2-shaped residue once Tier 1 has already matched.
            val TIER1_CLEANUP =
                Regex("""(?i)$SEP(?:$V_WORD|$T_WORD|book\s+|part\s+)$NUMB\s*$""")

            // Tier 2 (volume family), tried only if Tier 1 found nothing bare and no harvested
            // chapter/issue candidate exists.
            val TIER2_PATTERNS =
                listOf(
                    Regex("""(?i)$SEP$V_WORD$NUM\s*$""") to NumberKind.Volume,
                    Regex("""(?i)$SEP$T_WORD$NUM\s*$""") to NumberKind.Tome,
                    Regex("""(?i)${SEP}book\s+$NUM\s*$""") to NumberKind.Book,
                    Regex("""(?i)${SEP}part\s+$NUM\s*$""") to NumberKind.Part,
                )

            // Tier 3: loosest fallback, tried only if nothing above set a number.
            val VOLUME_MID_STRING =
                Regex("""(?i)\s+v(?:ol)?[._]?\s*(\d{1,3}(?:\.\d+)?)(?=[\s\-–]|$)""")
            val BARE_TRAILING_NUMBER = Regex("""(?i)\s+0*(\d{1,4}(?:\.\d+)?)\s*$""")

            /** Classifies a harvested tag group's trimmed content against the marker shapes. */
            fun classifyGroupContent(content: String): Pair<Float, NumberKind>? {
                for ((pattern, kind) in GROUP_CLASSIFIERS) {
                    val match = pattern.matchEntire(content) ?: continue
                    val value = match.groupValues[1].toFloatOrNull() ?: continue
                    return value to kind
                }
                return null
            }

            /** Chapter/Issue outrank Volume/Tome/Book/Part when two markers are both present. */
            fun precedenceRank(kind: NumberKind): Int =
                when (kind) {
                    NumberKind.Chapter, NumberKind.Issue -> 0
                    else -> 1
                }
        }
    }
