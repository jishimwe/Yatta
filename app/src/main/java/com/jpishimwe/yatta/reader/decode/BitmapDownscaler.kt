package com.jpishimwe.yatta.reader.decode

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.InputStream

internal const val THUMB_TARGET_PX = 256
internal const val COVER_THUMB_TARGET_PX = 960
internal const val THUMB_JPEG_QUALITY = 85

/**
 * Two-pass [BitmapFactory] downscale from a stream: pass 1 reads dimensions via
 * [BitmapFactory.Options.inJustDecodeBounds]; pass 2 decodes pixels at the computed
 * [BitmapFactory.Options.inSampleSize]. [openStream] is called twice so no seekable stream is
 * required — both ZIP entry streams and folder file streams qualify. Compresses result to JPEG at
 * [dest]. Returns true on success, false on any decode or I/O failure.
 */
fun downscaleStreamToJpeg(
    openStream: () -> InputStream,
    dest: File,
    targetPx: Int = THUMB_TARGET_PX,
): Boolean =
    runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream().use { BitmapFactory.decodeStream(it, null, boundsOpts) }
        val srcWidth = boundsOpts.outWidth.takeIf { it > 0 } ?: return@runCatching false

        var sampleSize = 1
        var halfWidth = srcWidth
        while (halfWidth / 2 >= targetPx) {
            halfWidth /= 2
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
            openStream().use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return@runCatching false

        val scaled =
            if (decoded.width > targetPx) {
                val h =
                    (decoded.height.toLong() * targetPx / decoded.width).toInt().coerceAtLeast(1)
                val s = Bitmap.createScaledBitmap(decoded, targetPx, h, true)
                decoded.recycle()
                s
            } else {
                decoded
            }

        dest.parentFile?.mkdirs()
        dest.outputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)
        }
        scaled.recycle()
        true
    }.getOrDefault(false)

/**
 * Convenience wrapper for file-backed sources: opens [src] as an [InputStream] twice (two-pass
 * decode) and delegates to [downscaleStreamToJpeg]. [CoverThumbnailExtractor] uses this path.
 */
fun downscaleToJpeg(
    src: File,
    dest: File,
    targetPx: Int = THUMB_TARGET_PX,
): Boolean =
    downscaleStreamToJpeg(openStream = {
        src.inputStream()
    }, dest = dest, targetPx = targetPx)
