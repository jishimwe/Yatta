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
import java.io.File

/**
 * Reads a folder of images as a comic (an unpacked CBZ), recursing into subfolders — a common shape
 * for per-chapter dumps (`ch01/001.jpg`, `ch02/001.jpg`, …). Image children are natural-sorted by
 * their full relative path, so chapters interleave correctly; hidden/system entries at any depth
 * ([hasHiddenOrSystemSegment]) are ignored. Each page is opened via the [FolderPageProvider] and
 * copied into the disk page-cache for a uniform file-backed telephoto path. Broken/missing/over-budget
 * pages degrade to [PageResult.Failed].
 *
 * The page list is snapshotted at construction — a folder whose *shape* (files added/removed) changes
 * mid-session isn't picked up until the comic is reopened. Cache keys, however, fold in each entry's
 * [FolderPageProvider.signature]: if a file's on-disk content changes without the source being
 * reconstructed (its size or mtime moves), the next [openPage]/[prefetch] detects the mismatch and
 * re-extracts instead of serving the stale cached copy.
 */
class FolderComicSource(
    private val comicId: String,
    private val provider: FolderPageProvider,
    private val cache: PageExtractionCache,
    private val sourceFactory: SubSamplingSourceFactory,
    private val ioDispatcher: CoroutineDispatcher,
    private val title: String? = null,
) : ComicSource {
    private val names: List<String> =
        provider
            .listNames()
            .filter { isImageName(it) && !hasHiddenOrSystemSegment(it) }
            .sortedWith(NaturalOrderComparator)

    override val pageCount: Int get() = names.size

    /** Visible for testing: the resolved page order. */
    internal fun pageNames(): List<String> = names

    override suspend fun openPage(index: Int): PageResult =
        withContext(ioDispatcher) {
            val name =
                names.getOrNull(index)
                    ?: return@withContext PageResult.Failed(index, PageError.MissingEntry)
            resolveCachedPage(
                comicId,
                index,
                cache,
                sourceFactory,
                contentSignature = provider.signature(name),
            ) { dest -> copyPage(name, dest) }
        }

    override suspend fun prefetch(index: Int) {
        withContext(ioDispatcher) {
            val name = names.getOrNull(index) ?: return@withContext
            runCatching {
                cache.getOrPut(comicId, index, signature = provider.signature(name)) { dest ->
                    copyPage(name, dest)
                }
            }
        }
    }

    override suspend fun pageDimensions(index: Int): IntSize? =
        withContext(ioDispatcher) {
            val name = names.getOrNull(index) ?: return@withContext null
            runCatching {
                provider.open(name).use { input ->
                    ImageHeaderReader.readOriented(input, ImageHeaderReader.SCAN_HEADER_BYTES)
                }
            }.getOrNull()?.let { IntSize(it.width, it.height) }
        }

    override suspend fun pageThumbnail(
        index: Int,
        dest: File,
        targetPx: Int,
    ): Boolean =
        withContext(ioDispatcher) {
            val name = names.getOrNull(index) ?: return@withContext false
            runCatching {
                downscaleStreamToJpeg({ provider.open(name) }, dest, targetPx)
            }.getOrDefault(false)
        }

    private fun copyPage(
        name: String,
        dest: File,
    ) {
        provider.open(name).use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        }
    }

    override suspend fun metadata(): ComicMetadata {
        val allNames = provider.listNames()
        val comicInfoName = allNames.firstOrNull { it.lowercase() == "comicinfo.xml" }
        val parsed =
            comicInfoName?.let { name ->
                runCatching { provider.open(name).use { ComicInfoParser.parse(it) } }.getOrNull()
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
        // Provider streams are opened per-page and closed in copyPage; nothing long-lived to release.
    }
}
