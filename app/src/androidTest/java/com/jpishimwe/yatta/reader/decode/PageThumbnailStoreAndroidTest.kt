package com.jpishimwe.yatta.reader.decode

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jpishimwe.yatta.reader.DecodeCorpus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * [PageThumbnailStore] against the real filesystem and the real JPEG encoder.
 *
 * The JVM `PageThumbnailStoreTest` covers the store's bookkeeping with stub generators that write
 * arbitrary bytes. This suite pairs it with the actual [downscaleStreamToJpeg] pipeline, so the
 * thing the store caches is a genuinely decodable thumbnail — the property that the OOM incident
 * behind Page Thumbnails v2 was really about.
 */
@RunWith(AndroidJUnit4::class)
class PageThumbnailStoreAndroidTest {
    @get:Rule
    val temp = TemporaryFolder()

    private fun store(maxBytes: Long = 8L * 1024 * 1024) =
        PageThumbnailStore(root = temp.newFolder(), maxBytes = maxBytes)

    private fun sourcePage(
        name: String,
        width: Int = 1600,
        height: Int = 2400,
    ) = DecodeCorpus.writePng(DecodeCorpus.banded(width, height), File(temp.root, name))

    @Test
    fun generatesADecodableThumbnailAtTheTargetSize() =
        runTest {
            val store = store()
            val page = sourcePage("page0.png")

            val thumb =
                store.getOrCreate("comic-a", 0) { dest ->
                    downscaleStreamToJpeg({ page.inputStream() }, dest, targetPx = THUMB_TARGET_PX)
                }

            assertNotNull("thumbnail generation should succeed for a real page", thumb)
            val decoded = BitmapFactory.decodeFile(thumb!!.absolutePath)
            assertNotNull("the cached file must be a decodable image, not arbitrary bytes", decoded)
            assertEquals(THUMB_TARGET_PX, decoded.width)
            // The source is 2:3, so the thumbnail must keep that ratio.
            assertEquals(THUMB_TARGET_PX * 3 / 2, decoded.height)
        }

    @Test
    fun reusesTheCachedThumbnailInsteadOfRegenerating() =
        runTest {
            val store = store()
            val page = sourcePage("page1.png")
            var generateCount = 0

            val generate: suspend (File) -> Boolean = { dest ->
                generateCount++
                downscaleStreamToJpeg({ page.inputStream() }, dest)
            }

            val first = store.getOrCreate("comic-a", 1, generate)
            val second = store.getOrCreate("comic-a", 1, generate)

            assertEquals("second read must be served from cache", 1, generateCount)
            assertEquals(first, second)
        }

    @Test
    fun returnsNullWhenTheSourceCannotBeDecoded() =
        runTest {
            val store = store()
            val broken = DecodeCorpus.truncate(sourcePage("broken.png"), 32)

            val thumb =
                store.getOrCreate("comic-b", 0) { dest ->
                    downscaleStreamToJpeg({ broken.inputStream() }, dest)
                }

            assertNull("a corrupt page must not leave a cache entry behind", thumb)
            assertEquals(0L, store.sizeBytes())
        }

    @Test
    fun evictsOldestEntriesOnceOverTheByteCap() =
        runTest {
            // A cap small enough that a handful of real thumbnails must push past it.
            val store = store(maxBytes = 24 * 1024)
            val page = sourcePage("evict.png", width = 1200, height = 1800)

            repeat(12) { index ->
                store.getOrCreate("comic-c", index) { dest ->
                    downscaleStreamToJpeg({ page.inputStream() }, dest, targetPx = THUMB_TARGET_PX)
                }
            }

            assertTrue(
                "store should stay near its cap, was ${store.sizeBytes()} bytes",
                store.sizeBytes() <= 24 * 1024 * 2,
            )
        }

    @Test
    fun evictComicDropsOnlyThatComicsEntries() =
        runTest {
            val store = store()
            val page = sourcePage("shared.png", width = 800, height = 1200)
            val generate: suspend (File) -> Boolean = { dest ->
                downscaleStreamToJpeg({ page.inputStream() }, dest)
            }

            store.getOrCreate("keep-me", 0, generate)
            store.getOrCreate("drop-me", 0, generate)
            val beforeBytes = store.sizeBytes()

            store.evictComic("drop-me")

            assertTrue("evicting one comic must free bytes", store.sizeBytes() < beforeBytes)
            assertTrue("the surviving comic's bytes must remain", store.sizeBytes() > 0L)
        }
}
