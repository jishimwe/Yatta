package com.jpishimwe.yatta.reader.decode

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

internal const val THUMB_TARGET_PX = 256
private const val THUMB_JPEG_QUALITY = 85

/**
 * Two-pass [BitmapFactory] downscale: reads dimensions without pixels, then decodes at a computed
 * [BitmapFactory.Options.inSampleSize] so the result width is close to [targetPx], then compresses
 * to JPEG at [dest]. Returns true on success, false on any decode or I/O failure.
 */
fun downscaleToJpeg(
    src: File,
    dest: File,
    targetPx: Int = THUMB_TARGET_PX,
): Boolean =
    runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(src.absolutePath, boundsOpts)
        val srcWidth = boundsOpts.outWidth.takeIf { it > 0 } ?: return@runCatching false

        var sampleSize = 1
        var halfWidth = srcWidth
        while (halfWidth / 2 >= targetPx) {
            halfWidth /= 2
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded =
            BitmapFactory.decodeFile(src.absolutePath, decodeOpts) ?: return@runCatching false

        val scaled =
            if (decoded.width > targetPx) {
                val h =
                    (decoded.height.toLong() * targetPx / decoded.width).toInt().coerceAtLeast(
                        1,
                    )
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
