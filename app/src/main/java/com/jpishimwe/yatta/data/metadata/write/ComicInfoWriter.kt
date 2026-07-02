package com.jpishimwe.yatta.data.metadata.write

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ReadingDirection
import org.xmlpull.v1.XmlPullParserFactory
import org.xmlpull.v1.XmlSerializer
import java.io.ByteArrayOutputStream

/**
 * Serializes a [ComicMetadata] to canonical `ComicInfo.xml` bytes — the ComicRack schema fields
 * [com.jpishimwe.yatta.data.scan.ComicInfoParser] reads. A mirror of that parser: pure Kotlin,
 * `XmlPullParserFactory`-based (works on both Android and the JVM test classpath via kxml2), and
 * round-trip tested against it.
 */
object ComicInfoWriter {
    fun write(metadata: ComicMetadata): ByteArray {
        val output = ByteArrayOutputStream()
        val serializer = XmlPullParserFactory.newInstance().newSerializer()
        serializer.setOutput(output, "UTF-8")
        serializer.startDocument("UTF-8", null)
        serializer.startTag(null, "ComicInfo")

        metadata.title?.let { tag(serializer, "Title", it) }
        metadata.series?.let { tag(serializer, "Series", it) }
        metadata.issueNumber?.let { tag(serializer, "Number", it.toString()) }
        metadata.volume?.let { tag(serializer, "Volume", it.toString()) }
        metadata.summary?.let { tag(serializer, "Summary", it) }
        metadata.writer?.let { tag(serializer, "Writer", it) }
        metadata.penciller?.let { tag(serializer, "Penciller", it) }
        metadata.genre?.let { tag(serializer, "Genre", it) }
        metadata.count?.let { tag(serializer, "Count", it.toString()) }
        metadata.web?.let { tag(serializer, "Web", it) }
        metadata.publisher?.let { tag(serializer, "Publisher", it) }
        metadata.year?.let { tag(serializer, "Year", it.toString()) }
        metadata.ageRating?.let { tag(serializer, "AgeRating", it) }
        metadata.languageIso?.let { tag(serializer, "LanguageISO", it) }
        metadata.readingDirection?.let { tag(serializer, "Manga", mangaValue(it)) }

        serializer.endTag(null, "ComicInfo")
        serializer.endDocument()
        return output.toByteArray()
    }

    private fun tag(
        serializer: XmlSerializer,
        name: String,
        value: String,
    ) {
        serializer.startTag(null, name)
        serializer.text(value)
        serializer.endTag(null, name)
    }

    /** Inverse of `ComicInfoParser.parseManga` — must round-trip Ltr specifically, not just "Yes". */
    private fun mangaValue(direction: ReadingDirection): String =
        when (direction) {
            ReadingDirection.Rtl -> "YesAndRightToLeft"
            ReadingDirection.Ltr -> "YesAndLeftToRight"
        }
}
