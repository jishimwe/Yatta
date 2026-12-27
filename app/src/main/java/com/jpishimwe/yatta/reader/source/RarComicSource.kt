package com.jpishimwe.yatta.reader.source

import androidx.compose.ui.unit.IntSize
import com.github.junrar.Archive
import com.github.junrar.rarfile.FileHeader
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
import java.io.File

/**
 * Reads a CBR (RAR4) archive using junrar over a [SeekableChannelOpener], so junrar reads headers
 * and entries by **seeking** the underlying file (via [ChannelVolumeManager]) rather than buffering
 * the whole archive into RAM — the `Archive(InputStream)` path OOMs on large CBRs. All archive
 * operations are serialized behind [mutex] because junrar's internal position pointer (the shared
 * channel) is mutable state — concurrent `getInputStream` calls would corrupt each other.
 *
 * Throws [com.jpishimwe.yatta.reader.UnsupportedComicFormatException] at the factory level for
 * RAR5 archives before this class is ever constructed.
 *
 * [channelOpener] is invoked once at construction; the channel it returns stays open for the
 * source's lifetime and is released by [close].
 */
class RarComicSource(
    private val comicId: String,
    channelOpener: SeekableChannelOpener,
    private val cache: PageExtractionCache,
    private val sourceFactory: SubSamplingSourceFactory,
    private val ioDispatcher: CoroutineDispatcher,
    private val title: String? = null,
) : ComicSource {
    private val mutex = Mutex()
    private val archive: Archive = Archive(ChannelVolumeManager(channelOpener), null, null)

    private val imageHeaders: List<FileHeader>
    private val comicInfoEntry: FileHeader?

    init {
        val all = archive.fileHeaders
        imageHeaders =
            all
                .filter { !it.isDirectory && isImageName(it.fileName ?: "") }
                .sortedWith(compareBy(NaturalOrderComparator) { it.fileName ?: "" })
        comicInfoEntry =
            all.firstOrNull {
                !it.isDirectory &&
                    it.fileName?.substringAfterLast('/')?.lowercase() == "comicinfo.xml"
            }
    }

    override val pageCount: Int get() = imageHeaders.size

    internal fun entryNames(): List<String> = imageHeaders.mapNotNull { it.fileName }

    override suspend fun openPage(index: Int): PageResult =
        withContext(ioDispatcher) {
            val header =
                imageHeaders.getOrNull(index)
                    ?: return@withContext PageResult.Failed(index, PageError.MissingEntry)
            resolveCachedPage(comicId, index, cache, sourceFactory) { dest ->
                extractHeader(header, dest)
            }
        }

    override suspend fun prefetch(index: Int) {
        withContext(ioDispatcher) {
            val header = imageHeaders.getOrNull(index) ?: return@withContext
            runCatching { cache.getOrPut(comicId, index) { dest -> extractHeader(header, dest) } }
        }
    }

    override suspend fun pageDimensions(index: Int): IntSize? =
        withContext(ioDispatcher) {
            val header = imageHeaders.getOrNull(index) ?: return@withContext null
            runCatching {
                mutex.withLock {
                    archive.getInputStream(header).use { input ->
                        ImageHeaderReader.readOriented(input, ImageHeaderReader.SCAN_HEADER_BYTES)
                    }
                }
            }.getOrNull()?.let { IntSize(it.width, it.height) }
        }

    private suspend fun extractHeader(
        header: FileHeader,
        dest: File,
    ) {
        mutex.withLock {
            archive.getInputStream(header).use { input ->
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
            val header = imageHeaders.getOrNull(index) ?: return@withContext false
            runCatching {
                mutex.withLock {
                    // downscaleStreamToJpeg opens the lambda twice (dimension pass + decode pass);
                    // each call to getInputStream repositions to the entry's data start, so both
                    // calls are correct within a single Mutex hold.
                    downscaleStreamToJpeg({ archive.getInputStream(header) }, dest, targetPx)
                }
            }.getOrDefault(false)
        }

    override suspend fun metadata(): ComicMetadata {
        val parsed =
            comicInfoEntry?.let { header ->
                runCatching {
                    mutex.withLock {
                        archive.getInputStream(header).use { ComicInfoParser.parse(it) }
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
        withContext(ioDispatcher) { runCatching { archive.close() } }
    }
}
