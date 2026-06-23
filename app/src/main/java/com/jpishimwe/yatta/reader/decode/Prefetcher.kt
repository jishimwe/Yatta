package com.jpishimwe.yatta.reader.decode

import com.jpishimwe.yatta.reader.ComicSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Warms the disk page-extraction cache for pages ±[radius] around the current page.
 * Calls [ComicSource.prefetch] off the IO thread (no [PageImage] allocated). Jobs outside
 * the new window are cancelled automatically when the page changes.
 */
class Prefetcher(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    private val radius: Int = RADIUS,
) {
    private val jobs = mutableMapOf<Int, Job>()

    fun warmAround(
        source: ComicSource,
        page: Int,
        pageCount: Int,
    ) {
        val window =
            ((page - radius)..(page + radius))
                .filter { it in 0 until pageCount && it != page }
                .toSet()
        val obsolete = jobs.keys - window
        obsolete.forEach { jobs.remove(it)?.cancel() }
        window.forEach { idx ->
            if (jobs[idx]?.isActive == true) return@forEach
            jobs[idx] =
                scope.launch(ioDispatcher) {
                    runCatching { source.prefetch(idx) }
                }
        }
    }

    fun cancel() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }

    companion object {
        const val RADIUS = 2
    }
}
