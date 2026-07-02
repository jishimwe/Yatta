package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.model.ReadingDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ComicInfoParserTest {
    private fun xml(body: String) =
        """<?xml version="1.0" encoding="utf-8"?><ComicInfo>$body</ComicInfo>"""
            .trimIndent()
            .byteInputStream()

    @Test
    fun `happy path - full fields`() {
        val input =
            xml(
                """
                <Title>Batman 1</Title>
                <Series>Batman</Series>
                <Number>1</Number>
                <Volume>2</Volume>
                <Summary>Dark Knight</Summary>
                <Writer>Bob Kane</Writer>
                <Penciller>Bob Kane</Penciller>
                <Manga>No</Manga>
                """.trimIndent(),
            )
        val meta = ComicInfoParser.parse(input)!!
        assertEquals("Batman 1", meta.title)
        assertEquals("Batman", meta.series)
        assertEquals(1f, meta.issueNumber)
        assertEquals(2, meta.volume)
        assertEquals("Dark Knight", meta.summary)
        assertEquals("Bob Kane", meta.writer)
        assertEquals("Bob Kane", meta.penciller)
        assertNull(meta.readingDirection)
    }

    @Test
    fun `metadata-fetch fields parsed`() {
        val input =
            xml(
                """
                <Genre>Action, Adventure</Genre>
                <Count>34</Count>
                <Web>https://example.com/batman</Web>
                <Publisher>DC Comics</Publisher>
                <Year>1939</Year>
                <AgeRating>Teen</AgeRating>
                <LanguageISO>en</LanguageISO>
                """.trimIndent(),
            )
        val meta = ComicInfoParser.parse(input)!!
        assertEquals("Action, Adventure", meta.genre)
        assertEquals(34, meta.count)
        assertEquals("https://example.com/batman", meta.web)
        assertEquals("DC Comics", meta.publisher)
        assertEquals(1939, meta.year)
        assertEquals("Teen", meta.ageRating)
        assertEquals("en", meta.languageIso)
    }

    @Test
    fun `partial XML - missing fields stay null`() {
        val input = xml("<Series>X-Men</Series>")
        val meta = ComicInfoParser.parse(input)!!
        assertEquals("X-Men", meta.series)
        assertNull(meta.title)
        assertNull(meta.issueNumber)
    }

    @Test
    fun `malformed XML returns null`() {
        val input = "<NotXml><<broken>>".byteInputStream()
        assertNull(ComicInfoParser.parse(input))
    }

    @Test
    fun `non-ComicInfo root element returns null`() {
        val input = """<?xml version="1.0"?><Library><Book>x</Book></Library>""".byteInputStream()
        assertNull(ComicInfoParser.parse(input))
    }

    @Test
    fun `Manga YesAndRightToLeft maps to RTL`() {
        val input = xml("<Manga>YesAndRightToLeft</Manga>")
        val meta = ComicInfoParser.parse(input)!!
        assertEquals(ReadingDirection.Rtl, meta.readingDirection)
    }

    @Test
    fun `Manga Yes maps to RTL`() {
        val input = xml("<Manga>Yes</Manga>")
        assertEquals(ReadingDirection.Rtl, ComicInfoParser.parse(input)!!.readingDirection)
    }

    @Test
    fun `Manga YesAndLeftToRight maps to LTR`() {
        val input = xml("<Manga>YesAndLeftToRight</Manga>")
        assertEquals(ReadingDirection.Ltr, ComicInfoParser.parse(input)!!.readingDirection)
    }

    @Test
    fun `Manga No leaves readingDirection null`() {
        val input = xml("<Manga>No</Manga>")
        assertNull(ComicInfoParser.parse(input)!!.readingDirection)
    }

    @Test
    fun `float issue number parsed correctly`() {
        val input = xml("<Number>12.5</Number>")
        assertEquals(12.5f, ComicInfoParser.parse(input)!!.issueNumber)
    }
}
