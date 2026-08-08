package com.jpishimwe.yatta.data.scan

import com.jpishimwe.yatta.di.ThumbnailsDir
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Disk store for cover thumbnails under [thumbsDir] (`filesDir/thumbs2`), one JPEG per comic keyed
 * by its `comicHash`. Pure `java.io.File` + coroutines so it unit-tests against a temp dir without
 * Android, mirroring [com.jpishimwe.yatta.reader.decode.PageThumbnailStore]'s shape.
 *
 * Unlike that store there is no LRU eviction here — one thumbnail per comic never grows unbounded
 * the way per-page thumbnails do (settings-truth-plan D3: no meter, no budget) — and generation
 * stays with [CoverThumbnailExtractor], which owns the decode; this class only owns the path and the
 * housekeeping (size, clear) the settings sheet's cover-thumbnail row needs.
 */
@Singleton
class CoverThumbnailStore
    @Inject
    constructor(
        @ThumbnailsDir private val thumbsDir: File,
    ) {
        init {
            thumbsDir.mkdirs()
        }

        /** Returns the canonical thumbnail file path for a [comicHash]; may not exist yet. */
        fun thumbFileFor(comicHash: String): File = File(thumbsDir, "$comicHash.jpg")

        /** Total bytes currently held by valid (non-temp) thumbnail entries. */
        suspend fun sizeBytes(): Long = entries().sumOf { it.length() }

        /**
         * Deletes every cover-thumbnail file. Does not touch Room's `cover_thumb_path` column —
         * pair with [com.jpishimwe.yatta.data.LibraryRepository.clearCoverThumbnails] so the two can
         * never drift apart (settings-truth-plan D4): a path left behind after its file is gone
         * renders a shell with no in-app route back except a rescan.
         */
        suspend fun clear() {
            entries().forEach { it.delete() }
        }

        // .tmp-filtering entries() from the start — the same bug fixed in ab0fdbd for the page-level
        // stores, where a raw listFiles() walk could delete or count a file an in-flight extraction
        // was still writing to.
        private fun entries(): List<File> =
            thumbsDir.listFiles { f -> f.isFile && !f.name.endsWith(".tmp") }?.toList()
                ?: emptyList()
    }
