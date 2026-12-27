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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import java.io.File

/**
 * Reads a CB7 / 7z archive using Commons Compress [SevenZFile] over a [SeekableChannelOpener].
 *
 * [SevenZFile] is single-cursor and NOT thread-safe — concurrent `getInputStream` calls on the
 * same instance corrupt the internal decompression state. All archive access is serialized behind
 * [mutex]. For solid-7z archives `getInputStream(entry)` decompresses from the block start each
 * time, so random page access is O(block), not O(1) — this is inherent to solid compression and
 * accepted for reading.
 *
 * The [SevenZFile] (and its underlying channel) remains open for the source's lifetime and is
 * released by [close].
 */
class SevenZipComicSource(
    private val comicId: String,
    channelOpener: SeekableChannelOpener,
    private val cache: PageExtractionCache,
    private val sourceFactory: SubSamplingSourceFactory,
    private val ioDispatcher: CoroutineDispatcher,
    private val title: String? = null,
) : ComicSource {
    private val mutex = Mutex()
    private val sevenZ: SevenZFile =
        SevenZFile.builder().setSeekableByteChannel(channelOpener.open()).get()

    private val entries: List<SevenZArchiveEntry>
    private val comicInfoEntry: SevenZArchiveEntry?

    init {
        val all = sevenZ.entries.toList()
        entries =
            all
                .filter { !it.isDirectory && isImageName(it.name ?: "") }
                .sortedWith(compareBy(NaturalOrderComparator) { it.name ?: "" })
        comicInfoEntry =
            all.firstOrNull {
                !it.isDirectory &&
                    it.name?.substringAfterLast('/')?.lowercase() == "comicinfo.xml"
            }
    }

    override val pageCount: Int get() = entries.size

    internal fun entryNames(): List<String> = entries.mapNotNull { it.name }

    override suspend fun openPage(index: Int): PageResult =
        withContext(ioDispatcher) {
            val entry =
                entries.getOrNull(index)
                    ?: return@withContext PageResult.Failed(index, PageError.MissingEntry)
            resolveCachedPage(comicId, index, cache, sourceFactory) { dest ->
                extractEntry(entry, dest)
            }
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
                mutex.withLock {
                    sevenZ.getInputStream(entry).use { input ->
                        ImageHeaderReader.readOriented(input, ImageHeaderReader.SCAN_HEADER_BYTES)
                    }
                }
            }.getOrNull()?.let { IntSize(it.width, it.height) }
        }

    private suspend fun extractEntry(
        entry: SevenZArchiveEntry,
        dest: File,
    ) {
        mutex.withLock {
            sevenZ.getInputStream(entry).use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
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
                mutex.withLock {
                    downscaleStreamToJpeg({ sevenZ.getInputStream(entry) }, dest, targetPx)
                }
            }.getOrDefault(false)
        }

    override suspend fun metadata(): ComicMetadata {
        val parsed =
            comicInfoEntry?.let { entry ->
                runCatching {
                    mutex.withLock {
                        sevenZ.getInputStream(entry).use { ComicInfoParser.parse(it) }
                    }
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
        )
    }

    override suspend fun close() {
        withContext(ioDispatcher) { runCatching { sevenZ.close() } }
    }
}
