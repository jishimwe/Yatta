package com.jpishimwe.yatta.reader.decode

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Bounded, LRU-evicted disk cache of downscaled page JPEG thumbnails, keyed by
 * `(comicId, pageIndex)`. Each entry is a small (~[THUMB_TARGET_PX]px wide) JPEG under [root].
 *
 * Pure JVM (java.io.File + coroutines) so it is unit-testable against a temp dir without Android.
 * Generation is supplied per-call via the [generate] lambda in [getOrCreate] — production passes
 * `source.pageThumbnail(index, dest)` which writes the JPEG straight from the source without
 * touching the full-res [PageExtractionCache].
 *
 * At most [concurrencyLimit] thumbnail generations run simultaneously, preventing heap spikes when
 * the page grid is flung through a long comic. Per-key locks de-duplicate concurrent requests for
 * the same page (the same page is generated at most once).
 *
 * Total cache size is tracked with an in-memory [AtomicLong] initialised from a single directory
 * scan at construction; subsequent adds and deletes update the counter in O(1).
 *
 * Call [evictComic] alongside [PageExtractionCache.evictComic] whenever a comic's underlying file
 * changes so stale thumbnails are never served.
 */
class PageThumbnailStore(
    private val root: File,
    private val maxBytes: Long,
    private val concurrencyLimit: Int = 4,
    private val now: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maxBytes > 0) { "maxBytes must be positive" }
        require(concurrencyLimit > 0) { "concurrencyLimit must be positive" }
        root.mkdirs()
    }

    // Initialised once from disk; all subsequent mutations are O(1).
    private val bytesCounter = AtomicLong(entries().sumOf { it.length() })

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
     * [generate] is called only when the thumbnail is missing. It receives the destination [File]
     * (a temp path managed by this store) and must write a valid JPEG to it, returning true on
     * success. Returns null if [generate] returns false or writes nothing.
     */
    suspend fun getOrCreate(
        comicId: String,
        pageIndex: Int,
        generate: suspend (dest: File) -> Boolean,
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
                val tmp = File(root, "$key.${System.nanoTime()}.tmp")
                try {
                    val ok = generate(tmp)
                    if (!ok || !tmp.isValidEntry()) return null
                    file.delete()
                    if (!tmp.renameTo(file)) tmp.copyTo(file, overwrite = true)
                } finally {
                    tmp.delete()
                }
                bytesCounter.addAndGet(file.length())
                file.touch()
            }
        }
        evictIfOverBudget()
        return file.takeIf { it.isValidEntry() }
    }

    /**
     * Removes every thumbnail for [comicId] (e.g. when its underlying file changed). Guarded by
     * [evictionLock] alongside [evictIfOverBudget] / [clear] so a concurrent mutation can never race
     * the counter: every writer only ever applies a delta, never an absolute value.
     */
    suspend fun evictComic(comicId: String) {
        val prefix = "${comicId}_"
        evictionLock.withLock {
            entries().filter { it.name.startsWith(prefix) }.forEach { f ->
                val len = f.length()
                if (f.delete()) bytesCounter.addAndGet(-len)
            }
        }
    }

    /** Total bytes currently held by valid (non-temp) thumbnail entries. O(1). Never negative, even
     *  if a lost race briefly under-counts a delete. */
    fun sizeBytes(): Long = bytesCounter.get().coerceAtLeast(0L)

    /** Clears the entire thumbnail cache. */
    suspend fun clear() {
        evictionLock.withLock {
            entries().forEach { f ->
                val len = f.length()
                if (f.delete()) bytesCounter.addAndGet(-len)
            }
        }
    }

    private suspend fun evictIfOverBudget() {
        if (bytesCounter.get() <= maxBytes) return
        evictionLock.withLock {
            if (bytesCounter.get() <= maxBytes) return
            val ordered = entries().sortedBy { it.lastModified() }
            for (entry in ordered) {
                if (bytesCounter.get() <= maxBytes) break
                val len = entry.length()
                if (entry.delete()) bytesCounter.addAndGet(-len)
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
