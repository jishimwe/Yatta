package com.jpishimwe.yatta.reader.source

import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.reader.ComicInfoParser
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.ImageHeaderReader
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.downscaleStreamToJpeg
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.util.Collections

/**
 * Reads a CBZ — a ZIP of ordered page images — with **random access to one entry at a time** over a
 * seekable channel (never loading the whole archive). Uses Commons Compress [ZipFile] over the
 * [SeekableChannelOpener]'s channel; the [ZipFile] (and thus the channel and its PFD) stays open for
 * the source's lifetime and is released by [close].
 *
 * Image entries are natural-sorted by name. [openPage] extracts one entry to the disk page-cache and
 * returns a file-backed telephoto source; broken/missing/over-budget pages degrade to
 * [PageResult.Failed] without aborting the comic.
 *
 * Constructed off the main thread (the [ZipFile] open reads the central directory).
 */
class ZipComicSource(
    private val comicId: String,
    channelOpener: SeekableChannelOpener,
    private val cache: PageExtractionCache,
    private val sourceFactory: SubSamplingSourceFactory,
    private val ioDispatcher: CoroutineDispatcher,
    private val title: String? = null,
) : ComicSource {
    private val zip: ZipFile = ZipFile.builder().setSeekableByteChannel(channelOpener.open()).get()

    private val allEntries: List<ZipArchiveEntry> = Collections.list(zip.entries)

    private val entries: List<ZipArchiveEntry> =
        allEntries
            .asSequence()
            .filter { !it.isDirectory && isImageName(it.name) }
            .sortedWith(compareBy(NaturalOrderComparator) { it.name })
            .toList()

    private val comicInfoEntry: ZipArchiveEntry? =
        allEntries.firstOrNull {
            !it.isDirectory &&
                it.name.substringAfterLast('/').lowercase() == "comicinfo.xml"
        }

    override val pageCount: Int get() = entries.size

    /** Visible for testing: the resolved page order. */
    internal fun entryNames(): List<String> = entries.map { it.name }

    override suspend fun openPage(index: Int): PageResult =
        withContext(ioDispatcher) {
            val entry =
                entries.getOrNull(index)
                    ?: return@withContext PageResult.Failed(index, PageError.MissingEntry)
            resolveCachedPage(
                comicId,
                index,
                cache,
                sourceFactory,
            ) { dest -> extractEntry(entry, dest) }
        }

    override suspend fun prefetch(index: Int) {
        withContext(ioDispatcher) {
            val entry = entries.getOrNull(index) ?: return@withContext
            runCatching { cache.getOrPut(comicId, index) { dest -> extractEntry(entry, dest) } }
        }
    }

    override suspend fun pageDimensions(index: Int): IntSize? =
        withContext(ioDispatcher) {
            val entry = entries.getOrNull(index) ?: return@withContext null
            runCatching {
                zip.getInputStream(entry).use { input ->
                    ImageHeaderReader.readOriented(input, ImageHeaderReader.SCAN_HEADER_BYTES)
                }
            }.getOrNull()?.let { IntSize(it.width, it.height) }
        }

    private fun extractEntry(
        entry: ZipArchiveEntry,
        dest: java.io.File,
    ) {
        zip.getInputStream(entry).use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
    }

    override suspend fun pageThumbnail(
        index: Int,
        dest: File,
        targetPx: Int,
    ): Boolean =
        withContext(ioDispatcher) {
            val entry = entries.getOrNull(index) ?: return@withContext false
            runCatching {
                downscaleStreamToJpeg({ zip.getInputStream(entry) }, dest, targetPx)
            }.getOrDefault(false)
        }

    override suspend fun metadata(): ComicMetadata {
        val parsed =
            comicInfoEntry?.let { entry ->
                runCatching {
                    zip
                        .getInputStream(
                            entry,
                        ).use { ComicInfoParser.parse(it) }
                }.getOrNull()
            }
        return ComicMetadata(
            pageCount = pageCount,
            title = parsed?.title ?: title,
            readingDirection = parsed?.readingDirection,
            series = parsed?.series,
            issueNumber = parsed?.issueNumber,
            volume = parsed?.volume,
            summary = parsed?.summary,
            writer = parsed?.writer,
            penciller = parsed?.penciller,
            genre = parsed?.genre,
            count = parsed?.count,
            web = parsed?.web,
            publisher = parsed?.publisher,
            year = parsed?.year,
            ageRating = parsed?.ageRating,
            languageIso = parsed?.languageIso,
        )
    }

    override suspend fun close() {
        withContext(ioDispatcher) { runCatching { zip.close() } }
    }
}
