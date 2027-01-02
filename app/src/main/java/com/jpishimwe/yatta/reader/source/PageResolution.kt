package com.jpishimwe.yatta.reader.source

import android.util.Log
import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.model.PageImage
import com.jpishimwe.yatta.reader.PageError
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.decode.ExifOrientationReader
import com.jpishimwe.yatta.reader.decode.ImageHeaderReader
import com.jpishimwe.yatta.reader.decode.MAX_SAFE_PAGE_EDGE_PX
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import java.io.File
import java.io.IOException

private const val TAG = "PageResolution"

/**
 * Shared tail for file-backed sources (ZIP, folder): extract one page to the disk cache via
 * [extract], reject giant pages, read intrinsic size + EXIF, and build the telephoto-backed
 * [PageImage]. Extraction/decode failures degrade to [PageResult.Failed] so one bad page never
 * aborts the comic. Caller is responsible for the dispatcher context.
 *
 * [contentSignature], when non-null, lets [cache] detect that a previously-cached page's underlying
 * content changed (e.g. a live folder's file was replaced) and re-extract instead of serving stale
 * bytes — see [PageExtractionCache.getOrPut]. Archive-backed sources leave it `null`: their bytes
 * come from a channel held open for the source's lifetime, so they can't drift mid-session the way a
 * folder's files can.
 */
internal suspend fun resolveCachedPage(
    comicId: String,
    index: Int,
    cache: PageExtractionCache,
    sourceFactory: SubSamplingSourceFactory,
    contentSignature: String? = null,
    extract: suspend (File) -> Unit,
): PageResult {
    val file =
        try {
            cache.getOrPut(comicId, index, contentSignature, extract)
        } catch (e: IOException) {
            Log.w(TAG, "Failed to extract page $index for comic $comicId", e)
            return PageResult.Failed(index, PageError.Corrupt)
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Failed to extract page $index for comic $comicId", e)
            return PageResult.Failed(index, PageError.Corrupt)
        }

    val size = ImageHeaderReader.read(file)
    if (size != null && size.longestEdge > MAX_SAFE_PAGE_EDGE_PX) {
        cache.evictPage(comicId, index)
        return PageResult.Failed(index, PageError.OverBudget)
    }

    val orientation = ExifOrientationReader.read(file)
    val orientedSize = size?.oriented(orientation)

    return PageResult.Image(
        PageImage(
            index = index,
            source = sourceFactory.create(file),
            intrinsicSize = orientedSize?.let { IntSize(it.width, it.height) },
            orientation = orientation,
        ),
    )
}
