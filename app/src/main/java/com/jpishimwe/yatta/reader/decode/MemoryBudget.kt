package com.jpishimwe.yatta.reader.decode

/**
 * Bounds on what the engine may decode and cache, derived from the **display size and per-app heap**
 * — never the device's total RAM. A single 4K double-page spread at ARGB_8888 is ~33 MB decoded, and
 * per-app heap is bounded (often 256 MB even on 12 GB tablets), so an unbounded decode target can OOM.
 *
 * @param maxPageDimensionPx longest edge a decoded page surface may have (drives telephoto's base
 *   downscale). Sized to the display's longest edge × [DEFAULT_ZOOM_HEADROOM] so a zoomed page still
 *   has sharp base tiles, but capped so it fits comfortably in heap.
 * @param maxDiskCacheBytes budget for the on-disk [PageExtractionCache].
 */
data class MemoryBudget(
    val maxPageDimensionPx: Int,
    val maxDiskCacheBytes: Long,
)

/** Headroom over the display's longest edge so zoomed-in tiles stay sharp (not nearest-neighbour). */
const val DEFAULT_ZOOM_HEADROOM: Float = 2.0f

/**
 * Absolute safety net: a page whose longest edge exceeds this is treated as over-budget and fails to
 * an error tile rather than risking a decoder crash. ~16K is a safe `BitmapRegionDecoder`/GL texture
 * bound; normal large BD scans stay well under it and tile fine. Independent of display size.
 */
const val MAX_SAFE_PAGE_EDGE_PX: Int = 16384

/** Fraction of the per-app heap a single decoded page surface is allowed to occupy. */
private const val HEAP_FRACTION_PER_PAGE: Float = 0.25f

/** Bytes per pixel for an ARGB_8888 bitmap. */
private const val BYTES_PER_PIXEL: Int = 4

/** Disk cache target as a multiple of one capped page's estimated extracted size. */
private const val DISK_CACHE_PAGES: Int = 16

/** Never let the disk page-cache fall below this, regardless of a tiny display. */
private const val MIN_DISK_CACHE_BYTES: Long = 64L * 1024 * 1024

/**
 * Pure function of display dimensions + heap class (passed in by the caller, which reads
 * `WindowMetrics` / `ActivityManager.memoryClass`). No Android types, so it is unit-testable without
 * an Activity or Robolectric.
 *
 * @param displayWidthPx current display width in px.
 * @param displayHeightPx current display height in px.
 * @param heapClassMb `ActivityManager.memoryClass` — the app's nominal max heap in MB.
 * @param zoomHeadroom multiplier over the display's longest edge (default [DEFAULT_ZOOM_HEADROOM]).
 */
fun computeMemoryBudget(
    displayWidthPx: Int,
    displayHeightPx: Int,
    heapClassMb: Int,
    zoomHeadroom: Float = DEFAULT_ZOOM_HEADROOM,
): MemoryBudget {
    require(displayWidthPx > 0 && displayHeightPx > 0) { "display dimensions must be positive" }
    require(heapClassMb > 0) { "heapClassMb must be positive" }
    require(zoomHeadroom >= 1f) { "zoomHeadroom must be >= 1" }

    val longestEdge = maxOf(displayWidthPx, displayHeightPx)
    val desiredDimension = (longestEdge * zoomHeadroom).toInt()

    // Cap the page dimension so a square decode at that size fits within the per-page heap fraction.
    val heapBytesPerPage = heapClassMb.toLong() * 1024 * 1024
    val maxPagePixels = (heapBytesPerPage * HEAP_FRACTION_PER_PAGE).toLong() / BYTES_PER_PIXEL
    val maxDimensionByHeap = Math.sqrt(maxPagePixels.toDouble()).toInt()
    val maxPageDimensionPx = minOf(desiredDimension, maxDimensionByHeap).coerceAtLeast(longestEdge)

    // Disk cache: room for ~DISK_CACHE_PAGES extracted pages. Estimate an extracted page at half the
    // decoded ARGB size (compressed on disk), using the capped page dimension as the area.
    val estimatedPageBytes = maxPageDimensionPx.toLong() * maxPageDimensionPx * BYTES_PER_PIXEL / 2
    val maxDiskCacheBytes =
        (estimatedPageBytes * DISK_CACHE_PAGES).coerceAtLeast(
            MIN_DISK_CACHE_BYTES,
        )

    return MemoryBudget(maxPageDimensionPx, maxDiskCacheBytes)
}
