package com.jpishimwe.yatta.ui.designsystem

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Process-level LRU cache: cover file path → extracted seed Color.
 *
 * Extraction runs on Dispatchers.Default using BitmapFactory + AndroidX Palette over the
 * already-downscaled cover thumbnail (~256 px), so it is fast and does not touch the paging path.
 * Null results (missing file, decode failure) are not cached so a retry is possible.
 */
@Singleton
class CoverPaletteCache
    @Inject
    constructor() {
        private val lru = LruMap<String, Color>(maxSize = 64)

        /**
         * Non-suspend synchronous read of an already-cached seed, or `null` if [coverPath] hasn't
         * been analyzed yet. Lets [rememberCoverSeedColor] seed its very first frame correctly on
         * every warm path (motion-grounding §4) instead of snapping from the theme primary once the
         * async [seedColorFor] lands.
         */
        fun peek(coverPath: String): Color? = lru.get(coverPath)

        suspend fun seedColorFor(coverPath: String): Color? {
            lru.get(coverPath)?.let { return it }
            val color = withContext(Dispatchers.Default) { extractColor(coverPath) } ?: return null
            lru.put(coverPath, color)
            return color
        }

        private fun extractColor(path: String): Color? =
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
                val palette = Palette.from(bmp).generate()
                val swatch = palette.vibrantSwatch ?: palette.dominantSwatch ?: return null
                Color(swatch.rgb)
            }.getOrNull()
    }

/** Pure-Kotlin thread-safe LRU backed by LinkedHashMap. No Android framework dependency. */
internal class LruMap<K, V>(
    private val maxSize: Int,
) {
    private val map =
        object : LinkedHashMap<K, V>(maxSize + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<K, V>) = size > maxSize
        }

    @Synchronized fun get(key: K): V? = map[key]

    @Synchronized fun put(
        key: K,
        value: V,
    ) {
        map[key] = value
    }
}
