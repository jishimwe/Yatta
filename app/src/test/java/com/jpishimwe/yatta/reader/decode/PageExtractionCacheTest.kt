package com.jpishimwe.yatta.reader.decode

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class PageExtractionCacheTest {
    @TempDir
    lateinit var dir: File

    private fun cache(
        maxBytes: Long,
        now: () -> Long = System::currentTimeMillis,
    ) = PageExtractionCache(File(dir, "pages"), maxBytes, now)

    @Test
    fun `getOrPut extracts once then serves from cache`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            var extractions = 0
            val extract: suspend (
                File,
            ) -> Unit = { f ->
                extractions++
                f.writeBytes(ByteArray(100))
            }

            val first = cache.getOrPut("comic", 3, extract = extract)
            val second = cache.getOrPut("comic", 3, extract = extract)

            assertEquals(first, second)
            assertEquals(1, extractions)
            assertEquals(100, first.length())
        }

    @Test
    fun `get returns null when absent and file when present`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            assertNull(cache.get("comic", 0))
            cache.getOrPut("comic", 0) { it.writeBytes(ByteArray(10)) }
            assertTrue(cache.get("comic", 0)?.exists() == true)
        }

    @Test
    fun `evicts least-recently-used entries when over budget`() =
        runTest {
            // Monotonic clock so write/touch recency is deterministic at ms granularity.
            var tick = 1_000L
            val cache =
                cache(maxBytes = 250, now = {
                    tick += 1_000
                    tick
                })
            // Three 100-byte pages exceed the 250-byte budget; the oldest must be evicted.
            cache.getOrPut("c", 0) { it.writeBytes(ByteArray(100)) }
            cache.getOrPut("c", 1) { it.writeBytes(ByteArray(100)) }
            cache.getOrPut("c", 2) { it.writeBytes(ByteArray(100)) }

            assertTrue(cache.sizeBytes() <= 250)
            assertNull(cache.get("c", 0)) // oldest evicted
            assertTrue(cache.get("c", 2)?.exists() == true) // newest kept
        }

    @Test
    fun `evictPage removes a single entry`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            cache.getOrPut("c", 5) { it.writeBytes(ByteArray(10)) }
            cache.evictPage("c", 5)
            assertNull(cache.get("c", 5))
        }

    @Test
    fun `failed extraction leaves no entry`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            runCatching { cache.getOrPut("c", 1) { error("boom") } }
            assertNull(cache.get("c", 1))
            assertFalse(cache.fileFor("c", 1).exists())
        }

    @Test
    fun `getOrPut re-extracts when the signature no longer matches the cached entry`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            cache.getOrPut("c", 0, signature = "size1-mtime1") { it.writeBytes(ByteArray(10)) }

            var reExtracted = false
            val file =
                cache.getOrPut("c", 0, signature = "size2-mtime2") {
                    reExtracted = true
                    it.writeBytes(ByteArray(20))
                }

            assertTrue(reExtracted, "a changed signature must force re-extraction")
            assertEquals(20, file.length())
        }

    @Test
    fun `getOrPut serves from cache when the signature still matches`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            var extractions = 0
            val extract: suspend (File) -> Unit = {
                extractions++
                it.writeBytes(ByteArray(10))
            }

            cache.getOrPut("c", 0, signature = "same", extract = extract)
            cache.getOrPut("c", 0, signature = "same", extract = extract)

            assertEquals(1, extractions)
        }

    @Test
    fun `a null signature skips the staleness check, matching pre-existing behaviour`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            var extractions = 0
            val extract: suspend (File) -> Unit = {
                extractions++
                it.writeBytes(ByteArray(10))
            }

            cache.getOrPut("c", 0, extract = extract)
            cache.getOrPut("c", 0, extract = extract)

            assertEquals(1, extractions)
        }

    @Test
    fun `evictComic removes only that comic's entries`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            cache.getOrPut("alpha", 0) { it.writeBytes(ByteArray(10)) }
            cache.getOrPut("alpha", 1) { it.writeBytes(ByteArray(10)) }
            cache.getOrPut("beta", 0) { it.writeBytes(ByteArray(10)) }

            cache.evictComic("alpha")

            assertNull(cache.get("alpha", 0))
            assertNull(cache.get("alpha", 1))
            assertTrue(cache.get("beta", 0)?.exists() == true)
        }

    @Test
    fun `clear leaves an in-flight tmp file untouched`() =
        runTest {
            val cache = cache(maxBytes = 1_000_000)
            cache.getOrPut("c", 0) { it.writeBytes(ByteArray(10)) }
            val tmp = File(dir, "pages/inflight.tmp")
            tmp.writeBytes(ByteArray(5))

            cache.clear()

            assertTrue(tmp.exists(), "an in-flight temp file must survive a clear()")
            assertNull(cache.get("c", 0))
        }
}
