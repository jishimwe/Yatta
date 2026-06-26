package com.jpishimwe.yatta.reader.decode

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded, LRU-evicted disk cache of downscaled page JPEG thumbnails, keyed by
 * `(comicId, pageIndex)`. Each entry is a small (~[THUMB_TARGET_PX]px wide) JPEG under [root].
 *
 * Pure JVM (java.io.File + coroutines) so it is unit-testable against a temp dir without Android.
 * The actual pixel decode is supplied by the caller via [downscale] — production wires
 * [downscaleToJpeg]; tests supply a no-op stub.
 *
 * At most [concurrencyLimit] thumbnail generations run simultaneously, preventing heap spikes when
 * the page grid is flung through a long comic. Per-key locks de-duplicate concurrent requests for
 * the same page (the same page is extracted at most once).
 *
 * Call [evictComic] alongside [PageExtractionCache.evictComic] whenever a comic's underlying file
 * changes so stale thumbnails are never served.
 */
class PageThumbnailStore(
    private val root: File,
    private val maxBytes: Long,
    private val downscale: (src: File, dest: File) -> Boolean,
    private val concurrencyLimit: Int = 4,
    private val now: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(concurrencyLimit > 0) { "concurrencyLimit must be positive" }
        root.mkdirs()
    }

    private val evictionLock = Mutex()
    private val keyLocks = ConcurrentHashMap<String, Mutex>()
    private val generationSemaphore = Semaphore(concurrencyLimit)

    private fun keyOf(
        comicId: String,
        pageIndex: Int,
    ): String = "${comicId}_$pageIndex.jpg"

    private fun fileFor(
        comicId: String,
        pageIndex: Int,
    ): File = File(root, keyOf(comicId, pageIndex))

    /**
     * Returns a cached thumbnail file for [comicId]/[pageIndex], generating it if absent.
     *
     * [ensureSource] is called only when the thumbnail is missing: it should ensure the full-res
     * page is in the reading cache and return that file, or null if the page cannot be read.
     * Returns null if [ensureSource] returns null or if downscaling fails.
     */
    suspend fun getOrCreate(
        comicId: String,
        pageIndex: Int,
        ensureSource: suspend () -> File?,
    ): File? {
        val file = fileFor(comicId, pageIndex)
        if (file.isValidEntry()) {
            file.touch()
            return file
        }

        generationSemaphore.withPermit {
            val key = keyOf(comicId, pageIndex)
            val lock = keyLocks.getOrPut(key) { Mutex() }
            lock.withLock {
                if (file.isValidEntry()) {
                    file.touch()
                    return file
                }
                val sourceFile = ensureSource() ?: return null
                val tmp = File(root, "$key.${System.nanoTime()}.tmp")
                try {
                    val ok = downscale(sourceFile, tmp)
                    if (!ok || !tmp.isValidEntry()) return null
                    file.delete()
                    if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
                } finally {
                    tmp.delete()
                }
                file.touch()
            }
        }
        evictIfOverBudget()
        return file.takeIf { it.isValidEntry() }
    }

    /** Removes every thumbnail for [comicId] (e.g. when its underlying file changed). */
    fun evictComic(comicId: String) {
        val prefix = "${comicId}_"
        root.listFiles { f -> f.name.startsWith(prefix) }?.forEach { it.delete() }
    }

    /** Total bytes currently held by valid (non-temp) thumbnail entries. */
    fun sizeBytes(): Long = entries().sumOf { it.length() }

    /** Clears the entire thumbnail cache. */
    fun clear() {
        root.listFiles()?.forEach { it.delete() }
    }

    private suspend fun evictIfOverBudget() {
        if (sizeBytes() <= maxBytes) return
        evictionLock.withLock {
            var total = sizeBytes()
            if (total <= maxBytes) return
            val ordered = entries().sortedBy { it.lastModified() }
            for (entry in ordered) {
                if (total <= maxBytes) break
                val len = entry.length()
                if (entry.delete()) total -= len
            }
        }
    }

    private fun entries(): List<File> =
        root.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") }?.toList() ?: emptyList()

    private fun File.isValidEntry(): Boolean = isFile && length() > 0L

    private fun File.touch() {
        setLastModified(now())
    }
}
