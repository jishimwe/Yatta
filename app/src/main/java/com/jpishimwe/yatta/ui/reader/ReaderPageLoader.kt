package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.scan.CoverThumbnailExtractor
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.decode.Prefetcher
import com.jpishimwe.yatta.reader.decode.SpreadCompositor
import com.jpishimwe.yatta.reader.decode.cropBoundsOf
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * [ReaderViewModel]'s page/spread/thumbnail/auto-crop/cover-update collaborator — owns the
 * per-session [cropBoundsCache] and performs off-thread decode, cache, and DB work without touching
 * UI state. Plain class constructed inside the VM (not `@Inject`ed), matching [VolumeNavigator] and
 * [ReaderSettingsPersister].
 */
internal class ReaderPageLoader(
    private val cache: PageExtractionCache,
    private val thumbnailStore: PageThumbnailStore,
    private val spreadCompositor: SpreadCompositor,
    private val coverExtractor: CoverThumbnailExtractor,
    private val libraryRepository: LibraryRepository,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val prefetcher = Prefetcher(scope = scope, ioDispatcher = ioDispatcher)

    /**
     * Auto-crop boxes for the open comic, keyed by page index. Deliberately a plain map rather
     * than the `LruCache` the plan sketched: it is cleared on every open, so it is already
     * bounded by one comic's page count, and each entry is four floats — an eviction policy
     * would cost more than it saves. Not persisted; re-deriving a box is one 128 px decode.
     */
    private val cropBoundsCache = mutableMapOf<Int, CropBounds>()

    /**
     * Crop boxes are per-page of *this* comic; carrying them across an open would apply one
     * page's margins to a different comic's page of the same index.
     */
    fun clearCropCache() {
        cropBoundsCache.clear()
    }

    fun cancelPrefetch() {
        prefetcher.cancel()
    }

    fun warmAround(
        source: ComicSource,
        centerIndex: Int,
        pageCount: Int,
    ) {
        prefetcher.warmAround(source, centerIndex, pageCount)
    }

    /** Resolve one page through [source]. Off-thread; returns [PageResult.Failed] if no source. */
    suspend fun loadPage(
        source: ComicSource?,
        index: Int,
    ): PageResult = source?.openPage(index) ?: PageResult.Failed(index, PageError.MissingEntry)

    /**
     * The auto-crop box for [index], analysed on first ask and memoised for the rest of this
     * comic's session. Returns [CropBounds.Full] — the identity crop — when auto-crop is off,
     * when no source is open, or when the page cannot be decoded, so a failure here can only
     * ever mean "no crop", never a broken page.
     *
     * Runs on [ioDispatcher]: it decodes a bitmap, which must not happen on the main thread.
     */
    suspend fun cropBounds(
        source: ComicSource?,
        comicId: String?,
        filterSpec: PageFilterSpec?,
        index: Int,
    ): CropBounds {
        if (filterSpec == null || !filterSpec.autoCrop) return CropBounds.Full
        val id = comicId ?: return CropBounds.Full
        cropBoundsCache[index]?.let { return it }

        if (loadPage(source, index) is PageResult.Failed) return CropBounds.Full
        val file = cache.fileFor(id, index).takeIf { it.exists() } ?: return CropBounds.Full
        val bounds = withContext(ioDispatcher) { cropBoundsOf(file) }
        cropBoundsCache[index] = bounds
        return bounds
    }

    /**
     * Returns the full-resolution extracted page file for sharing, extracting it first if it is
     * not yet in the cache. Returns null if no source is open or extraction fails.
     */
    suspend fun pageFileForShare(
        source: ComicSource?,
        comicId: String?,
        index: Int,
    ): File? {
        val id = comicId ?: return null
        if (loadPage(source, index) is PageResult.Failed) return null
        val file = cache.fileFor(id, index)
        return file.takeIf { it.exists() }
    }

    /**
     * Returns a downscaled thumbnail file for [index], or null if no source is open or the
     * source cannot produce a thumbnail. Delegates to [PageThumbnailStore] which keeps a
     * dedicated small-JPEG cache separate from the full-res reading [PageExtractionCache].
     * Thumbnail traffic never touches the reading cache — reading pages are never evicted.
     */
    suspend fun thumbnailFile(
        source: ComicSource?,
        comicId: String?,
        index: Int,
    ): File? {
        val id = comicId ?: return null
        val src = source ?: return null
        return thumbnailStore.getOrCreate(id, index) { dest -> src.pageThumbnail(index, dest) }
    }

    suspend fun loadSpread(
        source: ComicSource?,
        comicId: String?,
        leftIndex: Int,
        rightIndex: Int,
    ): PageResult {
        val cId = comicId ?: return PageResult.Failed(0, PageError.MissingEntry)
        val src = source ?: return PageResult.Failed(0, PageError.MissingEntry)

        if (leftIndex < 0 && rightIndex >= 0) return loadPage(src, rightIndex)
        if (rightIndex < 0 && leftIndex >= 0) return loadPage(src, leftIndex)
        if (leftIndex < 0) return PageResult.Failed(0, PageError.MissingEntry)

        val leftResult = src.openPage(leftIndex)
        if (leftResult is PageResult.Failed) return leftResult
        val rightResult = src.openPage(rightIndex)
        if (rightResult is PageResult.Failed) return rightResult

        val leftFile = cache.fileFor(cId, leftIndex).takeIf { it.exists() }
        val rightFile = cache.fileFor(cId, rightIndex).takeIf { it.exists() }

        return spreadCompositor.stitch(cId, leftIndex, rightIndex, leftFile, rightFile)
    }

    /** Regenerates this comic's cover thumbnail from [pageIndex] and writes it to the DB. */
    fun setCoverFromPage(
        source: ComicSource?,
        comicId: String?,
        dbId: Long?,
        seriesId: Long?,
        pageIndex: Int,
    ) {
        val id = comicId ?: return
        val src = source ?: return
        val resolvedDbId = dbId ?: return
        scope.launch(ioDispatcher) {
            val destFile = coverExtractor.thumbFileFor(id)
            val ok = coverExtractor.extractTo(src, id, destFile, pageIndex)
            if (!ok) return@launch
            libraryRepository.updateCoverThumb(resolvedDbId, destFile.absolutePath)
            if (seriesId != null) libraryRepository.setSeriesCover(seriesId, resolvedDbId)
        }
    }
}
