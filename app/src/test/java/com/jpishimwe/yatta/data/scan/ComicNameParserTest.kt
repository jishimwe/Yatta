package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.model.NumberKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ComicNameParserTest {
    private val parser = ComicNameParser()

    private fun assertParsed(
        filename: String,
        series: String,
        number: Float?,
        numberKind: NumberKind,
        year: Int?,
    ) {
        val parsed = parser.parse(filename)
        assertEquals(series, parsed.series, "series")
        assertEquals(number, parsed.number, "number")
        assertEquals(numberKind, parsed.numberKind, "numberKind")
        assertEquals(year, parsed.year, "year")
    }

    // region volume

    @Test
    fun `parses manga volume example correctly`() {
        assertParsed(
            "Naruto v01 (2003) (Digital) (AnHeroGold-Empire).cbz",
            "Naruto",
            1.0f,
            NumberKind.Volume,
            2003,
        )
    }

    @Test
    fun `parses bracketed volume marker`() {
        assertParsed("Bleach [v05] [Digital].cbz", "Bleach", 5.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses parenthesized volume marker with uppercase V`() {
        assertParsed("Naruto (V01) (2003).cbz", "Naruto", 1.0f, NumberKind.Volume, 2003)
    }

    @Test
    fun `parses parenthesized volume marker lowercase`() {
        assertParsed("One Piece (v05).cbz", "One Piece", 5.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses parenthesized volume marker uppercase`() {
        assertParsed("One Piece (V05).cbz", "One Piece", 5.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses bracketed volume marker bare`() {
        assertParsed("One Piece [v05].cbz", "One Piece", 5.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses full-word Vol with period and space`() {
        assertParsed("Attack on Titan Vol. 5.cbz", "Attack on Titan", 5.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses full-word Vol fused with period`() {
        assertParsed("Attack on Titan Vol.5.cbz", "Attack on Titan", 5.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses leading-group-stripped bracketed volume`() {
        assertParsed("[Group] Naruto v01 [Digital].cbz", "Naruto", 1.0f, NumberKind.Volume, null)
    }

    @Test
    fun `parses parenthesized fully-tagged volume`() {
        assertParsed(
            "Naruto (v01) (2003) (Digital) (AnHeroGold-Empire).cbz",
            "Naruto",
            1.0f,
            NumberKind.Volume,
            2003,
        )
    }

    @Test
    fun `parses fractional volume`() {
        assertParsed("Series v1.5.cbz", "Series", 1.5f, NumberKind.Volume, null)
    }

    // endregion

    // region tome

    @Test
    fun `parses BD tome example correctly`() {
        assertParsed(
            "Vinland Saga Tome 27 (2023) [Digital].cbz",
            "Vinland Saga",
            27.0f,
            NumberKind.Tome,
            2023,
        )
    }

    @Test
    fun `parses bare tome marker`() {
        assertParsed("One Piece t01.cbz", "One Piece", 1.0f, NumberKind.Tome, null)
    }

    @Test
    fun `parses parenthesized bare tome marker`() {
        assertParsed("Series (T01).cbz", "Series", 1.0f, NumberKind.Tome, null)
    }

    // endregion

    // region chapter

    @Test
    fun `parses parenthesized chapter marker`() {
        assertParsed(
            "One Piece (c01) (Scanlation).cbz",
            "One Piece",
            1.0f,
            NumberKind.Chapter,
            null,
        )
    }

    @Test
    fun `parses parenthesized bare chapter marker`() {
        assertParsed("One Piece (c01).cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses bracketed bare chapter marker`() {
        assertParsed("One Piece [c01].cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses bare chapter marker`() {
        assertParsed("One Piece c01.cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses chapter marker with dated tag`() {
        assertParsed("Chainsaw Man c001 (2018).cbz", "Chainsaw Man", 1.0f, NumberKind.Chapter, 2018)
    }

    @Test
    fun `parses full-word Chapter with no leading dash`() {
        assertParsed("One Piece Chapter 1.cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses Ch with space`() {
        assertParsed("One Piece Ch 01.cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses Ch fused`() {
        assertParsed("One Piece Ch01.cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses fractional chapter`() {
        assertParsed("One Piece c001.5.cbz", "One Piece", 1.5f, NumberKind.Chapter, null)
    }

    // endregion

    // region issue

    @Test
    fun `parses Western issue example correctly`() {
        assertParsed(
            "Absolute Batman 011 (2025) (Digital) (Shan-Empire).cbz",
            "Absolute Batman",
            11.0f,
            NumberKind.Issue,
            2025,
        )
    }

    @Test
    fun `parses hash issue marker with year`() {
        assertParsed("One Piece #01 (2020).cbz", "One Piece", 1.0f, NumberKind.Issue, 2020)
    }

    @Test
    fun `parses no dot space issue marker`() {
        assertParsed("One Piece no. 01.cbz", "One Piece", 1.0f, NumberKind.Issue, null)
    }

    @Test
    fun `parses no dot fused issue marker`() {
        assertParsed("One Piece no.01.cbz", "One Piece", 1.0f, NumberKind.Issue, null)
    }

    @Test
    fun `parses No capitalized issue marker`() {
        assertParsed("One Piece No. 01.cbz", "One Piece", 1.0f, NumberKind.Issue, null)
    }

    @Test
    fun `parses full-word Issue with no leading dash`() {
        assertParsed("One Piece Issue 1.cbz", "One Piece", 1.0f, NumberKind.Issue, null)
    }

    @Test
    fun `parses full-word Issue with leading dash`() {
        assertParsed("One Piece - Issue 1.cbz", "One Piece", 1.0f, NumberKind.Issue, null)
    }

    @Test
    fun `parses issue-number title that shares an Annual qualifier`() {
        assertParsed("Batman Annual #1 (2020).cbz", "Batman Annual", 1.0f, NumberKind.Issue, 2020)
    }

    // endregion

    // region dual-marker

    @Test
    fun `chapter wins over harvested volume tag`() {
        assertParsed(
            "One Piece c1094 (v106) [Deezer-Empire].cbz",
            "One Piece",
            1094.0f,
            NumberKind.Chapter,
            null,
        )
    }

    @Test
    fun `chapter wins over bare volume prefix`() {
        assertParsed("One Piece v100 c1005.cbz", "One Piece", 1005.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `chapter wins when volume word precedes chapter word`() {
        assertParsed(
            "One Piece Volume 01 Chapter 001.cbz",
            "One Piece",
            1.0f,
            NumberKind.Chapter,
            null,
        )
    }

    @Test
    fun `chapter wins over trailing volume tag regardless of tag order (chapter first)`() {
        assertParsed(
            "One Piece (c001) (v01) (Digital).cbz",
            "One Piece",
            1.0f,
            NumberKind.Chapter,
            null,
        )
    }

    @Test
    fun `chapter wins over trailing volume tag regardless of tag order (volume first)`() {
        assertParsed(
            "One Piece (v01) (c001) (Digital).cbz",
            "One Piece",
            1.0f,
            NumberKind.Chapter,
            null,
        )
    }

    @Test
    fun `bare volume prefix is stripped as cleanup even when chapter is bare`() {
        assertParsed(
            "My Hero Academia v01 c001.cbz",
            "My Hero Academia",
            1.0f,
            NumberKind.Chapter,
            null,
        )
    }

    @Test
    fun `harvested volume wins over a bare chapter range, unlike a single bare chapter`() {
        // VIZ Media digital releases bundle several chapters per volume; the range's start isn't a
        // real chapter identifier the way a single bare chapter number is. Locked in by
        // FilenameParserTest's `chapter range with volume in parens parses the volume, for every
        // volume` (added in 8e0dc9f after a "1 of 27 volumes match" investigation).
        assertParsed(
            "Claymore - c001-004 (v01) [Digital] [VIZ Media].cbz",
            "Claymore",
            1.0f,
            NumberKind.Volume,
            null,
        )
    }

    // endregion

    // region ranges

    @Test
    fun `parses chapter range with ch prefix`() {
        assertParsed("One Piece ch100-105.cbz", "One Piece", 100.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses chapter range with repeated c prefix`() {
        assertParsed("One Piece c001-c005.cbz", "One Piece", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses bare issue range`() {
        assertParsed("One-Punch Man 001-005.cbz", "One-Punch Man", 1.0f, NumberKind.Issue, null)
    }

    // endregion

    // region mid-title

    @Test
    fun `parses mid-string issue number with discarded chapter title`() {
        assertParsed(
            "Demon Slayer - 001 - Cruelty (2019).cbz",
            "Demon Slayer",
            1.0f,
            NumberKind.Issue,
            2019,
        )
    }

    // endregion

    // region webtoon

    @Test
    fun `parses SxxExx episode marker`() {
        assertParsed("Tower of God S01E05.cbz", "Tower of God", 5.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses full-word Episode marker`() {
        assertParsed("Tower of God Episode 005.cbz", "Tower of God", 5.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `parses Ep dot fused episode marker`() {
        assertParsed("Tower of God Ep.05.cbz", "Tower of God", 5.0f, NumberKind.Chapter, null)
    }

    // endregion

    // region tag-stripping

    @Test
    fun `strips leading scanlator tag and recognizes bare chapter`() {
        assertParsed("[ScanGroup] Naruto - c001.cbz", "Naruto", 1.0f, NumberKind.Chapter, null)
    }

    @Test
    fun `western volume-year plus hash issue keeps the issue and ignores the year-volume`() {
        assertParsed("Spider-Man v2021 #05.cbz", "Spider-Man", 5.0f, NumberKind.Issue, null)
    }

    // endregion

    // region no-number

    @Test
    fun `no number at all leaves series untouched`() {
        assertParsed("One Piece.cbz", "One Piece", null, NumberKind.Unknown, null)
    }

    @Test
    fun `year range in parens is not mistaken for a number`() {
        assertParsed("One Piece (2020-2021).cbz", "One Piece", null, NumberKind.Unknown, null)
    }

    @Test
    fun `dot-style scene naming is deliberately left unparsed`() {
        assertParsed(
            "Series.Name.v01.Digital-Group.cbz",
            "Series.Name.v01.Digital-Group",
            null,
            NumberKind.Unknown,
            null,
        )
    }

    // endregion
}
