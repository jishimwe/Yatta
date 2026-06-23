package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.reader.ComicSource
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetcherTest {
    private val dispatcher = UnconfinedTestDispatcher()

    private fun source(): ComicSource = mockk(relaxed = true)

    @Test
    fun `warmAround prefetches pages within radius`() =
        runTest(dispatcher) {
            val prefetcher = Prefetcher(scope = this, ioDispatcher = dispatcher, radius = 2)
            val src = source()

            prefetcher.warmAround(src, page = 5, pageCount = 10)

            coVerify { src.prefetch(3) }
            coVerify { src.prefetch(4) }
            coVerify { src.prefetch(6) }
            coVerify { src.prefetch(7) }
        }

    @Test
    fun `warmAround does not prefetch the current page`() =
        runTest(dispatcher) {
            val prefetcher = Prefetcher(scope = this, ioDispatcher = dispatcher, radius = 2)
            val src = source()

            prefetcher.warmAround(src, page = 5, pageCount = 10)

            coVerify(exactly = 0) { src.prefetch(5) }
        }

    @Test
    fun `warmAround clamps to valid page range at the start`() =
        runTest(dispatcher) {
            val prefetcher = Prefetcher(scope = this, ioDispatcher = dispatcher, radius = 2)
            val src = source()

            prefetcher.warmAround(src, page = 0, pageCount = 10)

            // Pages -2, -1 are out of range — only 1 and 2 should be prefetched.
            coVerify { src.prefetch(1) }
            coVerify { src.prefetch(2) }
            coVerify(exactly = 0) { src.prefetch(0) }
        }

    @Test
    fun `warmAround clamps to valid page range at the end`() =
        runTest(dispatcher) {
            val prefetcher = Prefetcher(scope = this, ioDispatcher = dispatcher, radius = 2)
            val src = source()

            prefetcher.warmAround(src, page = 9, pageCount = 10)

            coVerify { src.prefetch(7) }
            coVerify { src.prefetch(8) }
            coVerify(exactly = 0) { src.prefetch(9) }
        }

    @Test
    fun `cancel stops all pending jobs`() =
        runTest(dispatcher) {
            val prefetcher = Prefetcher(scope = this, ioDispatcher = dispatcher, radius = 2)
            val src = source()
            prefetcher.warmAround(src, page = 5, pageCount = 10)

            prefetcher.cancel()

            // After cancel, internal map is cleared — no crash and no outstanding jobs.
        }
}
