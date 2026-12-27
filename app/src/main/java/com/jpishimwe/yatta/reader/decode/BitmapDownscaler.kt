package com.jpishimwe.yatta.reader.decode

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import com.jpishimwe.yatta.model.ExifOrientation
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer

internal const val THUMB_TARGET_PX = 256
internal const val COVER_THUMB_TARGET_PX = 960
internal const val THUMB_JPEG_QUALITY = 85

/**
 * Decodes [source] straight to a width of [targetPx], preserving aspect ratio, using
 * [ImageDecoder.setTargetSize] so the scale happens **during** decode with real filtering.
 *
 * Why not `BitmapFactory.inSampleSize`, which this used to do: `inSampleSize` averages for JPEG
 * (libjpeg scales in the DCT domain) but **point-samples for PNG**, dropping pixels rather than
 * combining them. Measured on a 1 px checkerboard at `targetPx = 256`, the old path returned a
 * uniformly black image — mean luminance 0.0 where the source averages 127.5. That is textbook
 * aliasing, it is worst on exactly the regular high-frequency patterns manga screentones are made
 * of, and PNG pages are common in scanlated CBZs. `setTargetSize` returns mean 127.0 for both PNG
 * and JPEG. (`setTargetSampleSize` is *not* a fix — it is the same point-sampling mechanism.)
 *
 * Memory is better than before, not worse: `ImageDecoder` never materialises the full-size bitmap,
 * so the old intermediate — up to twice the target edge, ~15 MB for a 960 px cover thumbnail — is
 * gone. Nothing is upscaled: a source already narrower than [targetPx] decodes at its own size.
 *
 * Returns null on any decode failure so callers keep failing softly rather than throwing.
 */
private fun decodeScaled(
    source: ImageDecoder.Source,
    targetPx: Int,
): Bitmap? =
    runCatching {
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software allocation: the result is compressed and, in tests, pixel-read — neither is
            // valid on a hardware bitmap.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val srcWidth = info.size.width
            val srcHeight = info.size.height
            if (srcWidth > targetPx && srcHeight > 0) {
                val targetHeight =
                    (srcHeight.toLong() * targetPx / srcWidth).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetPx, targetHeight)
            }
        }
    }.getOrNull()

/**
 * Applies [orientation] to [bitmap] (horizontal flip first, then clockwise rotation — matching
 * `ExifInterface` and telephoto's `ExifAwareBitmapPainter`). Recycles [bitmap] if a new instance is
 * allocated.
 */
internal fun applyExifOrientation(
    bitmap: Bitmap,
    orientation: ExifOrientation,
): Bitmap {
    if (orientation == ExifOrientation.Normal) return bitmap
    val matrix =
        Matrix().apply {
            if (orientation.isFlippedHorizontally) postScale(-1f, 1f)
            if (orientation.rotationDegrees != 0) postRotate(orientation.rotationDegrees.toFloat())
        }
    val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    if (transformed !== bitmap) bitmap.recycle()
    return transformed
}

/**
 * Decodes [src] upright (EXIF-oriented) so its longest edge is at most [maxLongestEdge]. Primary
 * path uses [ImageDecoder] (auto-orients and filters during decode); falls back to EXIF-aware
 * two-pass [BitmapFactory] if [ImageDecoder] refuses the input.
 */
fun decodeScaledLongestEdge(
    src: File,
    maxLongestEdge: Int,
): Bitmap? =
    decodeScaledLongestEdgeImageDecoder(src, maxLongestEdge)
        ?: decodeScaledLongestEdgeLegacy(src, maxLongestEdge)

private fun decodeScaledLongestEdgeImageDecoder(
    src: File,
    maxLongestEdge: Int,
): Bitmap? =
    runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(src)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
            val srcWidth = info.size.width
            val srcHeight = info.size.height
            val longest = maxOf(srcWidth, srcHeight)
            if (longest > maxLongestEdge && srcWidth > 0 && srcHeight > 0) {
                val targetWidth =
                    (srcWidth.toLong() * maxLongestEdge / longest).toInt().coerceAtLeast(1)
                val targetHeight =
                    (srcHeight.toLong() * maxLongestEdge / longest).toInt().coerceAtLeast(1)
                decoder.setTargetSize(targetWidth, targetHeight)
            }
        }
    }.getOrNull()

private fun decodeScaledLongestEdgeLegacy(
    src: File,
    maxLongestEdge: Int,
): Bitmap? =
    runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.path, opts)
        val longestEdge = maxOf(opts.outWidth, opts.outHeight)
        if (longestEdge <= 0) return@runCatching null
        val sampleSize =
            if (longestEdge > maxLongestEdge) {
                Integer.highestOneBit(longestEdge / maxLongestEdge)
            } else {
                1
            }
        val decoded =
            BitmapFactory.decodeFile(
                src.path,
                BitmapFactory.Options().apply { inSampleSize = sampleSize },
            ) ?: return@runCatching null
        val oriented = applyExifOrientation(decoded, ExifOrientationReader.read(src))
        val orientedLongest = maxOf(oriented.width, oriented.height)
        if (orientedLongest > maxLongestEdge) {
            val w =
                (oriented.width.toLong() * maxLongestEdge / orientedLongest)
                    .toInt()
                    .coerceAtLeast(1)
            val h =
                (oriented.height.toLong() * maxLongestEdge / orientedLongest)
                    .toInt()
                    .coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, w, h, true)
            if (scaled !== oriented) oriented.recycle()
            scaled
        } else {
            oriented
        }
    }.getOrNull()

/**
 * Legacy two-pass [BitmapFactory] downscale, kept **only** as a fallback for sources [ImageDecoder]
 * refuses. It carries the PNG point-sampling flaw described on [decodeScaled], so it must never
 * become the primary path — if a format ever needs it routinely, fix the format instead.
 */
private fun decodeScaledLegacy(
    openStream: () -> InputStream,
    targetPx: Int,
): Bitmap? =
    runCatching {
        val orientation = openStream().use { ExifOrientationReader.read(it) }
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream().use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null
        val srcWidth =
            if (orientation.swapsDimensions) boundsOpts.outHeight else boundsOpts.outWidth

        var sampleSize = 1
        var halfWidth = srcWidth
        while (halfWidth / 2 >= targetPx) {
            halfWidth /= 2
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
            openStream().use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return@runCatching null
        val oriented = applyExifOrientation(decoded, orientation)

        if (oriented.width > targetPx) {
            val h = (oriented.height.toLong() * targetPx / oriented.width).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(oriented, targetPx, h, true)
            if (scaled !== oriented) oriented.recycle()
            scaled
        } else {
            oriented
        }
    }.getOrNull()

private fun writeJpeg(
    bitmap: Bitmap,
    dest: File,
): Boolean {
    dest.parentFile?.mkdirs()
    val ok =
        dest.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
        }
    bitmap.recycle()
    return ok
}

/**
 * Downscales the image behind [openStream] to [targetPx] wide and writes it to [dest] as JPEG.
 * Returns true on success, false on any decode or I/O failure.
 *
 * [openStream] is now called **once** (it used to be called twice, for a separate dimension pass) —
 * the bytes are buffered so [ImageDecoder] can read them. Callers serialising archive access, such
 * as `RarComicSource`, only get an easier contract from this, never a harder one.
 */
fun downscaleStreamToJpeg(
    openStream: () -> InputStream,
    dest: File,
    targetPx: Int = THUMB_TARGET_PX,
): Boolean =
    runCatching {
        val bytes = openStream().use { it.readBytes() }
        if (bytes.isEmpty()) return@runCatching false
        val bitmap =
            decodeScaled(ImageDecoder.createSource(ByteBuffer.wrap(bytes)), targetPx)
                ?: decodeScaledLegacy({ bytes.inputStream() }, targetPx)
                ?: return@runCatching false
        writeJpeg(bitmap, dest)
    }.getOrDefault(false)

/**
 * Decodes [src] to a bitmap at most [targetPx] wide and hands it back **unencoded** — the one
 * downscale path that does not write a JPEG, because its caller
 * ([analyzeCropBounds][com.jpishimwe.yatta.reader.decode.analyzeCropBounds]) wants pixels, and
 * round-tripping through JPEG would add compression artefacts to the very luminance thresholds it
 * measures. Returns null on any decode failure, like its siblings.
 *
 * The caller owns the returned bitmap and should recycle it once read.
 */
fun decodeScaledBitmap(
    src: File,
    targetPx: Int,
): Bitmap? =
    decodeScaled(ImageDecoder.createSource(src), targetPx)
        ?: decodeScaledLegacy({ src.inputStream() }, targetPx)

/**
 * File-backed convenience wrapper — [CoverThumbnailExtractor][com.jpishimwe.yatta.data.scan.CoverThumbnailExtractor]
 * uses this path. Decodes from the file directly, so nothing is buffered in memory.
 */
fun downscaleToJpeg(
    src: File,
    dest: File,
    targetPx: Int = THUMB_TARGET_PX,
): Boolean =
    runCatching {
        val bitmap =
            decodeScaled(ImageDecoder.createSource(src), targetPx)
                ?: decodeScaledLegacy({ src.inputStream() }, targetPx)
                ?: return@runCatching false
        writeJpeg(bitmap, dest)
    }.getOrDefault(false)
