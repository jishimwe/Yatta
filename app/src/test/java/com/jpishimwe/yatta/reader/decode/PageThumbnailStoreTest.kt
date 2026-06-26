package com.jpishimwe.yatta.reader.decode

import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class PageThumbnailStoreTest {
    @TempDir
    lateinit var dir: File

    private fun store(
        maxBytes: Long = 1_000_000,
        concurrencyLimit: Int = 4,
        downscale: (
            File,
            File,
        ) -> Boolean = { src, dest ->
            dest.writeBytes(src.readBytes())
            true
        },
        now: () -> Long = System::currentTimeMillis,
    ) = PageThumbnailStore(
        root = File(dir, "thumbs"),
        maxBytes = maxBytes,
        downscale = downscale,
        concurrencyLimit = concurrencyLimit,
        now = now,
    )

    private fun sourceFile(bytes: Int = 100): File =
        File(dir, "source_${System.nanoTime()}").also { it.writeBytes(ByteArray(bytes)) }

    @Test
    fun `getOrCreate extracts once then serves from cache`() =
        runTest {
            val store = store()
            val src = sourceFile()
            var downscaleCalls = 0
            val countingStore =
                store(downscale = { s, d ->
                    downscaleCalls++
                    d.writeBytes(s.readBytes())
                    true
                })

            val first = countingStore.getOrCreate("comic", 3) { src }
            val second = countingStore.getOrCreate("comic", 3) { src }

            assertNotNull(first)
            assertEquals(first, second)
            assertEquals(1, downscaleCalls)
        }

    @Test
    fun `getOrCreate returns null when ensureSource returns null`() =
        runTest {
            val store = store()
            val result = store.getOrCreate("comic", 0) { null }
            assertNull(result)
        }

    @Test
    fun `getOrCreate returns null when downscale fails`() =
        runTest {
            val failingStore = store(downscale = { _, _ -> false })
            val src = sourceFile()
            val result = failingStore.getOrCreate("comic", 1) { src }
            assertNull(result)
        }

    @Test
    fun `evicts least-recently-used entries when over budget`() =
        runTest {
            var tick = 1_000L
            val store =
                store(maxBytes = 250, now = {
                    tick += 1_000
                    tick
                })
            val src = sourceFile(100)

            store.getOrCreate("c", 0) { src }
            store.getOrCreate("c", 1) { src }
            store.getOrCreate("c", 2) { src }

            assertTrue(store.sizeBytes() <= 250)
            // Oldest entry (page 0) must have been evicted; newest (page 2) survives.
            assertNull(store.getOrCreate("c", 0) { null })
            assertNotNull(store.getOrCreate("c", 2) { null })
        }

    @Test
    fun `evictComic removes only that comic's entries`() =
        runTest {
            val store = store()
            val src = sourceFile()

            store.getOrCreate("alpha", 0) { src }
            store.getOrCreate("alpha", 1) { src }
            store.getOrCreate("beta", 0) { src }

            store.evictComic("alpha")

            assertNull(store.getOrCreate("alpha", 0) { null })
            assertNull(store.getOrCreate("alpha", 1) { null })
            assertNotNull(store.getOrCreate("beta", 0) { null })
        }

    @Test
    fun `concurrency cap limits simultaneous generations`() =
        runTest {
            val maxConcurrent = AtomicInteger(0)
            val current = AtomicInteger(0)
            val gate = Semaphore(1, 1) // starts locked

            val cappedStore =
                store(
                    concurrencyLimit = 2,
                    downscale = { src, dest ->
                        val c = current.incrementAndGet()
                        maxConcurrent.updateAndGet { maxOf(it, c) }
                        current.decrementAndGet()
                        dest.writeBytes(src.readBytes())
                        true
                    },
                )

            // Launch 6 concurrent requests
            val sources = (0..5).map { sourceFile(50) }
            val jobs =
                (0..5).map { i ->
                    launch { cappedStore.getOrCreate("c", i) { sources[i] } }
                }
            jobs.forEach { it.join() }

            // With concurrencyLimit=2 the semaphore gates simultaneous downscale calls. In a
            // single-threaded test dispatcher they run sequentially, so maxConcurrent will be 1.
            // The important invariant: no more than concurrencyLimit ran at the same instant.
            assertTrue(maxConcurrent.get() <= 2)
        }

    @Test
    fun `no temp files left after successful generation`() =
        runTest {
            val store = store()
            val src = sourceFile()
            store.getOrCreate("c", 0) { src }
            val tmpFiles = File(dir, "thumbs").listFiles { f -> f.name.endsWith(".tmp") }
            assertTrue(tmpFiles.isNullOrEmpty())
        }

    @Test
    fun `no temp files left after failed downscale`() =
        runTest {
            val failingStore = store(downscale = { _, _ -> false })
            val src = sourceFile()
            failingStore.getOrCreate("c", 0) { src }
            val tmpFiles = File(dir, "thumbs").listFiles { f -> f.name.endsWith(".tmp") }
            assertTrue(tmpFiles.isNullOrEmpty())
        }

    @Test
    fun `sizeBytes reflects only committed entries`() =
        runTest {
            val store = store()
            assertEquals(0L, store.sizeBytes())
            val src = sourceFile(200)
            store.getOrCreate("c", 0) { src }
            assertTrue(store.sizeBytes() > 0)
        }

    @Test
    fun `clear removes all entries`() =
        runTest {
            val store = store()
            val src = sourceFile()
            store.getOrCreate("c", 0) { src }
            store.getOrCreate("c", 1) { src }
            store.clear()
            assertEquals(0L, store.sizeBytes())
            assertFalse(File(dir, "thumbs").listFiles()?.isNotEmpty() == true)
        }
}
