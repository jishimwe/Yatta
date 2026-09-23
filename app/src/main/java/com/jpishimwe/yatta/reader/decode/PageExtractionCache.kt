package com.jpishimwe.yatta.reader.decode

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded, LRU-evicted disk cache of extracted page files, keyed by `(comicId, pageIndex)`. Each
 * entry is one extracted page written to [root] (a subdir of the app cache dir). Survives memory
 * pressure and lets telephoto do true tiling off a seekable file.
 *
 * Pure JVM (`java.io.File`) so it is unit-testable against a temp dir without Android. Extraction is
 * supplied by the caller via [getOrPut] so this class stays format-agnostic.
 *
 * Recency is tracked by file `lastModified`; eviction removes the oldest entries until the total is
 * within [maxBytes]. Concurrent requests for the same page are de-duplicated by a per-key lock, so a
 * page is extracted at most once even under prefetch + on-demand contention.
 */
class PageExtractionCache(
    private val root: File,
    private val maxBytes: Long,
    private val now: () -> Long = System::currentTimeMillis,
) {
    init {
        require(maxBytes > 0) { "maxBytes must be positive" }
        root.mkdirs()
    }

    private val evictionLock = Mutex()
    private val keyLocks = ConcurrentHashMap<String, Mutex>()

    private fun keyOf(
        comicId: String,
        pageIndex: Int,
    ): String = "${comicId}_$pageIndex"

    /** Deterministic cache file path for a page (may not exist yet). */
    fun fileFor(
        comicId: String,
        pageIndex: Int,
    ): File = File(root, keyOf(comicId, pageIndex))

    /** Returns the cached file if present (touching it for LRU), else `null`. */
    suspend fun get(
        comicId: String,
        pageIndex: Int,
    ): File? {
        val file = fileFor(comicId, pageIndex)
        return if (file.isValidEntry()) file.also { it.touch() } else null
    }

    /**
     * Returns the cached page file, extracting it via [extract] (which must write the page bytes to
     * the file it is handed) if absent. Extraction goes to a temp file then atomically renames in, so
     * a crashed/partial extraction never leaves a corrupt cache entry. Throws if [extract] throws or
     * produces no bytes — callers map that to a per-page failure.
     *
     * [signature], when non-null, is recorded alongside the cached entry (a tiny sidecar file) and
     * compared on the next call: a mismatch means the source's underlying content changed since this
     * entry was cached, so it's treated as a miss and re-extracted rather than served stale. Passing
     * `null` (the default) skips the check entirely and trusts whatever is already cached, matching
     * the cache's original comicId+pageIndex-only behaviour — used by sources whose bytes can't drift
     * mid-session.
     */
    suspend fun getOrPut(
        comicId: String,
        pageIndex: Int,
        signature: String? = null,
        extract: suspend (File) -> Unit,
    ): File {
        val key = keyOf(comicId, pageIndex)
        val file = File(root, key)
        val sigFile = sigFileFor(key)
        val lock = keyLocks.getOrPut(key) { Mutex() }
        lock.withLock {
            if (file.isValidEntry() && matchesSignature(sigFile, signature)) {
                file.touch()
                return file
            }
            val tmp = File(root, "$key.${System.nanoTime()}.tmp")
            try {
                extract(tmp)
                check(tmp.isValidEntry()) { "extraction produced no bytes for $key" }
                file.delete()
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                }
            } finally {
                tmp.delete()
            }
            writeSignature(sigFile, signature)
            file.touch()
        }
        evictIfOverBudget()
        return file
    }

    private fun sigFileFor(key: String): File = File(root, "$key.sig")

    private fun matchesSignature(
        sigFile: File,
        signature: String?,
    ): Boolean {
        if (signature == null) return true
        val recorded = if (sigFile.isFile) runCatching { sigFile.readText() }.getOrNull() else null
        return recorded == signature
    }

    private fun writeSignature(
        sigFile: File,
        signature: String?,
    ) {
        if (signature == null) {
            sigFile.delete()
        } else {
            sigFile.writeText(signature)
        }
    }

    /** Total bytes currently held by valid (non-temp) entries. */
    fun sizeBytes(): Long = entries().sumOf { it.length() }

    /** Removes a single page entry (e.g. an over-budget page we refuse to serve), and its signature. */
    fun evictPage(
        comicId: String,
        pageIndex: Int,
    ) {
        val key = keyOf(comicId, pageIndex)
        fileFor(comicId, pageIndex).delete()
        sigFileFor(key).delete()
    }

    /** Removes every entry for a comic (e.g. when its underlying files changed), signatures included. */
    fun evictComic(comicId: String) {
        val prefix = "${comicId}_"
        root
            .listFiles { f -> f.isFile && !f.name.endsWith(".tmp") && f.name.startsWith(prefix) }
            ?.forEach { it.delete() }
    }

    /** Clears the whole cache, including signature sidecar files. */
    fun clear() {
        root.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") }?.forEach { it.delete() }
    }

    /**
     * Raw-key variant for composite entries (e.g. spread pages) not indexed by a single page
     * integer. Same atomic temp→rename + per-key de-dup semantics as [getOrPut].
     */
    suspend fun getOrPutRaw(
        rawKey: String,
        extract: suspend (File) -> Unit,
    ): File {
        val file = File(root, rawKey)
        val lock = keyLocks.getOrPut(rawKey) { Mutex() }
        lock.withLock {
            if (file.isValidEntry()) {
                file.touch()
                return file
            }
            val tmp = File(root, "$rawKey.${System.nanoTime()}.tmp")
            try {
                extract(tmp)
                check(tmp.isValidEntry()) { "extraction produced no bytes for $rawKey" }
                file.delete()
                if (!tmp.renameTo(file)) {
                    tmp.copyTo(file, overwrite = true)
                }
            } finally {
                tmp.delete()
            }
            file.touch()
        }
        evictIfOverBudget()
        return file
    }

    private suspend fun evictIfOverBudget() {
        if (sizeBytes() <= maxBytes) return
        evictionLock.withLock {
            var total = sizeBytes()
            if (total <= maxBytes) return
            // Oldest first (least-recently touched).
            val ordered = entries().sortedBy { it.lastModified() }
            for (entry in ordered) {
                if (total <= maxBytes) break
                val len = entry.length()
                if (entry.delete()) total -= len
            }
        }
    }

    /** Real cached page/spread files only — excludes in-flight `.tmp` and signature `.sig` sidecars. */
    private fun entries(): List<File> =
        root
            .listFiles { f -> f.isFile && !f.name.endsWith(".tmp") && !f.name.endsWith(".sig") }
            ?.toList() ?: emptyList()

    private fun File.isValidEntry(): Boolean = isFile && length() > 0L

    private fun File.touch() {
        setLastModified(now())
    }
}
