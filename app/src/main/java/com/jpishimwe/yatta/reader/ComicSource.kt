package com.jpishimwe.yatta.reader

import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import java.io.File

/**
 * The one interface the whole app reads through. Every format (CBZ, folder, PDF, and later CBR/CB7/
 * CBT) implements this; the reader UI never knows which one it is using.
 *
 * All page access is `suspend` — extraction and decode happen off the main thread. A page resolves
 * to a [PageResult], so a single broken/missing/over-budget page degrades to an error tile instead
 * of aborting the whole comic.
 */
interface ComicSource {
    /** Total number of pages. Known cheaply at open time. */
    val pageCount: Int

    /** Resolve one page to a telephoto-ready source (or a per-page failure). Off-thread, idempotent. */
    suspend fun openPage(index: Int): PageResult

    /**
     * Page pixel dimensions read cheaply from the file header — **no full decode**. Used to lay out
     * spread mode: a landscape page is already a two-page spread and must occupy a slot alone instead
     * of being paired with a neighbour. Returns `null` when the size can't be cheaply determined
     * (unparseable header). Off-thread.
     */
    suspend fun pageDimensions(index: Int): IntSize?

    /** Warm the disk page-cache for [index] without allocating a [PageImage]. Used by the prefetcher. */
    suspend fun prefetch(index: Int)

    /** Thin Phase-1 metadata (page count, optional title/direction); `null` if none available. */
    suspend fun metadata(): ComicMetadata?

    /**
     * Decode page [index] straight to a small JPEG at [dest], no wider than [targetPx]. Never
     * materializes a full-res file or bitmap; independent of the reading [com.jpishimwe.yatta.reader.decode.PageExtractionCache].
     * Returns true on success, false on any failure. Defaults to false so future sources (CBR/CB7/
     * CBT) that haven't added thumbnail support yet compile without changes.
     */
    suspend fun pageThumbnail(
        index: Int,
        dest: File,
        targetPx: Int = THUMB_TARGET_PX,
    ): Boolean = false

    /** Release file descriptors / pdfium handles. The reader calls this when the comic is closed. */
    suspend fun close()
}

/** Outcome of [ComicSource.openPage]. A failure keeps the comic open and pageable. */
sealed interface PageResult {
    data class Image(
        val page: PageImage,
    ) : PageResult

    data class Failed(
        val index: Int,
        val reason: PageError,
    ) : PageResult
}

/** Why a single page could not be resolved. Open-level failures use the reader's error state instead. */
enum class PageError {
    /** Index out of range, or the entry is absent from the archive/folder. */
    MissingEntry,

    /** Entry exists but failed to extract or decode (truncated/garbled bytes). */
    Corrupt,

    /** Page exceeds the per-page memory budget and cannot be safely decoded. */
    OverBudget,

    /** Recognized but unsupported image format. */
    Unsupported,
}
