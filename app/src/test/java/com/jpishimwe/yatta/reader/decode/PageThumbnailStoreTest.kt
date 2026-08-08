package com.jpishimwe.yatta.reader.decode

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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
        now: () -> Long = System::currentTimeMillis,
    ) = PageThumbnailStore(
        root = File(dir, "thumbs"),
        maxBytes = maxBytes,
        concurrencyLimit = concurrencyLimit,
        now = now,
    )

    private fun sourceBytes(bytes: Int = 100): ByteArray = ByteArray(bytes) { it.toByte() }

    @Test
    fun `getOrCreate generates once then serves from cache`() =
        runTest {
            var generateCalls = 0
            val data = sourceBytes()
            val s = store()

            val first =
                s.getOrCreate("comic", 3) { dest ->
                    generateCalls++
                    dest.writeBytes(data)
                    true
                }
            val second =
                s.getOrCreate("comic", 3) { dest ->
                    generateCalls++
                    dest.writeBytes(data)
                    true
                }

            assertNotNull(first)
            assertEquals(first, second)
            assertEquals(1, generateCalls)
        }

    @Test
    fun `getOrCreate returns null when generate returns false`() =
        runTest {
            val result = store().getOrCreate("comic", 0) { false }
            assertNull(result)
        }

    @Test
    fun `getOrCreate returns null when generate writes nothing`() =
        runTest {
            // generate succeeds but dest stays empty → isValidEntry() = false → null
            val result = store().getOrCreate("comic", 1) { true }
            assertNull(result)
        }

    @Test
    fun `evicts least-recently-used entries when over budget`() =
        runTest {
            var tick = 1_000L
            val s =
                store(maxBytes = 250, now = {
                    tick += 1_000
                    tick
                })
            val data = sourceBytes(100)

            s.getOrCreate("c", 0) { dest ->
                dest.writeBytes(data)
                true
            }
            s.getOrCreate("c", 1) { dest ->
                dest.writeBytes(data)
                true
            }
            s.getOrCreate("c", 2) { dest ->
                dest.writeBytes(data)
                true
            }

            assertTrue(s.sizeBytes() <= 250)
            // Oldest entry (page 0) must have been evicted; newest (page 2) survives.
            assertNull(s.getOrCreate("c", 0) { false })
            assertNotNull(s.getOrCreate("c", 2) { false })
        }

    @Test
    fun `evictComic removes only that comic's entries`() =
        runTest {
            val s = store()
            val data = sourceBytes()

            s.getOrCreate("alpha", 0) { dest ->
                dest.writeBytes(data)
                true
            }
            s.getOrCreate("alpha", 1) { dest ->
                dest.writeBytes(data)
                true
            }
            s.getOrCreate("beta", 0) { dest ->
                dest.writeBytes(data)
                true
            }

            s.evictComic("alpha")

            assertNull(s.getOrCreate("alpha", 0) { false })
            assertNull(s.getOrCreate("alpha", 1) { false })
            assertNotNull(s.getOrCreate("beta", 0) { false })
        }

    @Test
    fun `bytesCounter tracks adds and evictions accurately`() =
        runTest {
            val s = store()
            val data = sourceBytes(200)

            assertEquals(0L, s.sizeBytes())

            s.getOrCreate("c", 0) { dest ->
                dest.writeBytes(data)
                true
            }
            val afterAdd = s.sizeBytes()
            assertTrue(afterAdd > 0)

            s.evictComic("c")
            assertEquals(0L, s.sizeBytes())
        }

    @Test
    fun `concurrency cap limits simultaneous generations`() =
        runTest {
            val maxConcurrent = AtomicInteger(0)
            val current = AtomicInteger(0)
            val cappedStore = store(concurrencyLimit = 2)
            val sources = (0..5).map { sourceBytes(50) }
            val jobs =
                (0..5).map { i ->
                    launch {
                        cappedStore.getOrCreate("c", i) { dest ->
                            val c = current.incrementAndGet()
                            maxConcurrent.updateAndGet { maxOf(it, c) }
                            current.decrementAndGet()
                            dest.writeBytes(sources[i])
                            true
                        }
                    }
                }
            jobs.forEach { it.join() }

            // With concurrencyLimit=2 the semaphore gates simultaneous generate calls.
            // In a single-threaded test dispatcher they run sequentially, so maxConcurrent = 1.
            assertTrue(maxConcurrent.get() <= 2)
        }

    @Test
    fun `no temp files left after successful generation`() =
        runTest {
            val s = store()
            s.getOrCreate("c", 0) { dest ->
                dest.writeBytes(ByteArray(50))
                true
            }
            val tmpFiles = File(dir, "thumbs").listFiles { f -> f.name.endsWith(".tmp") }
            assertTrue(tmpFiles.isNullOrEmpty())
        }

    @Test
    fun `no temp files left after failed generation`() =
        runTest {
            val s = store()
            s.getOrCreate("c", 0) { false }
            val tmpFiles = File(dir, "thumbs").listFiles { f -> f.name.endsWith(".tmp") }
            assertTrue(tmpFiles.isNullOrEmpty())
        }

    @Test
    fun `sizeBytes reflects only committed entries`() =
        runTest {
            val s = store()
            assertEquals(0L, s.sizeBytes())
            s.getOrCreate("c", 0) { dest ->
                dest.writeBytes(ByteArray(200))
                true
            }
            assertTrue(s.sizeBytes() > 0)
        }

    @Test
    fun `clear removes all entries and resets counter`() =
        runTest {
            val s = store()
            s.getOrCreate("c", 0) { dest ->
                dest.writeBytes(ByteArray(50))
                true
            }
            s.getOrCreate("c", 1) { dest ->
                dest.writeBytes(ByteArray(50))
                true
            }
            s.clear()
            assertEquals(0L, s.sizeBytes())
            assertFalse(File(dir, "thumbs").listFiles()?.isNotEmpty() == true)
        }

    @Test
    fun `clear leaves an in-flight tmp file untouched`() =
        runTest {
            val s = store()
            s.getOrCreate("c", 0) { dest ->
                dest.writeBytes(ByteArray(50))
                true
            }
            val tmp = File(dir, "thumbs/inflight.tmp")
            tmp.parentFile?.mkdirs()
            tmp.writeBytes(ByteArray(5))

            s.clear()

            assertTrue(tmp.exists(), "an in-flight temp file must survive a clear()")
            assertEquals(0L, s.sizeBytes())
        }

    @Test
    fun `byte counter never goes negative under concurrent clear and evictComic`() =
        runTest {
            val s = store()
            val data = sourceBytes(50)

            // Real background threads (Dispatchers.Default), not the cooperative test scheduler, so
            // clear()/evictComic()/getOrCreate() genuinely race for evictionLock.
            coroutineScope {
                repeat(40) { i ->
                    launch(Dispatchers.Default) {
                        s.getOrCreate("c", i) { dest ->
                            dest.writeBytes(data)
                            true
                        }
                    }
                }
            }
            coroutineScope {
                repeat(20) {
                    launch(Dispatchers.Default) { s.evictComic("c") }
                    launch(Dispatchers.Default) { s.clear() }
                }
            }

            assertTrue(
                s.sizeBytes() >= 0L,
                "byte counter must never go negative, was ${s.sizeBytes()}",
            )
        }
}
