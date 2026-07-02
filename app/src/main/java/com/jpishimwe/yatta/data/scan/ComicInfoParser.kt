package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ReadingDirection
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.InputStream

/**
 * Parses `ComicInfo.xml` (the ComicRack metadata standard) from a byte stream into a [ComicMetadata].
 * Uses XmlPull (available on both Android and the JVM unit-test classpath) so it's testable without
 * the Android framework. Returns null on malformed or non-ComicInfo XML.
 *
 * Called by [ZipComicSource] and [FolderComicSource] inside their `metadata()` implementations.
 */
object ComicInfoParser {
    fun parse(stream: InputStream): ComicMetadata? =
        runCatching {
            val factory = XmlPullParserFactory.newInstance()
            val parser = factory.newPullParser()
            parser.setInput(stream, null)
            parseDocument(parser)
        }.getOrNull()

    private fun parseDocument(parser: XmlPullParser): ComicMetadata? {
        // Advance to the root START_TAG
        while (parser.eventType != XmlPullParser.START_TAG) {
            if (parser.eventType == XmlPullParser.END_DOCUMENT) return null
            parser.next()
        }
        if (parser.name != "ComicInfo") return null

        var title: String? = null
        var series: String? = null
        var issueNumber: Float? = null
        var volume: Int? = null
        var summary: String? = null
        var writer: String? = null
        var penciller: String? = null
        var direction: ReadingDirection? = null
        var genre: String? = null
        var count: Int? = null
        var web: String? = null
        var publisher: String? = null
        var year: Int? = null
        var ageRating: String? = null
        var languageIso: String? = null

        parser.next()
        while (!(parser.eventType == XmlPullParser.END_TAG && parser.name == "ComicInfo")) {
            if (parser.eventType == XmlPullParser.END_DOCUMENT) break
            if (parser.eventType == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "Title" -> title = parser.nextText()
                    "Series" -> series = parser.nextText()
                    "Number" -> issueNumber = parser.nextText().trim().toFloatOrNull()
                    "Volume" -> volume = parser.nextText().trim().toIntOrNull()
                    "Summary" -> summary = parser.nextText()
                    "Writer" -> writer = parser.nextText()
                    "Penciller" -> penciller = parser.nextText()
                    "Manga" -> direction = parseManga(parser.nextText())
                    "Genre" -> genre = parser.nextText()
                    "Count" -> count = parser.nextText().trim().toIntOrNull()
                    "Web" -> web = parser.nextText()
                    "Publisher" -> publisher = parser.nextText()
                    "Year" -> year = parser.nextText().trim().toIntOrNull()
                    "AgeRating" -> ageRating = parser.nextText()
                    "LanguageISO" -> languageIso = parser.nextText()
                    else -> parser.next()
                }
            } else {
                parser.next()
            }
        }

        return ComicMetadata(
            pageCount = 0,
            title = title,
            readingDirection = direction,
            series = series,
            issueNumber = issueNumber,
            volume = volume,
            summary = summary,
            writer = writer,
            penciller = penciller,
            genre = genre,
            count = count,
            web = web,
            publisher = publisher,
            year = year,
            ageRating = ageRating,
            languageIso = languageIso,
        )
    }

    private fun parseManga(value: String): ReadingDirection? =
        when (value.trim()) {
            "Yes", "YesAndRightToLeft" -> ReadingDirection.Rtl
            "YesAndLeftToRight" -> ReadingDirection.Ltr
            else -> null
        }
}
