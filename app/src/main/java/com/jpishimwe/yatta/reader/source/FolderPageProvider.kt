package com.jpishimwe.yatta.reader.source

import java.io.InputStream

/**
 * Supplies the raw page byte-streams of a folder comic. Abstracted so [FolderComicSource] stays
 * Android-free and unit-testable: production enumerates a SAF tree URI via `ContentResolver`, tests
 * wrap a real directory. Names are raw (unfiltered/unsorted) — the source filters to images and
 * natural-sorts.
 *
 * [listNames] recurses into subfolders: a name may be a `/`-separated relative path
 * (e.g. `ch01/001.jpg`), always using `/` regardless of platform, so natural-sort comparisons are
 * stable across providers. Implementations are free to skip descending into hidden or system
 * directories for their own efficiency, but [FolderComicSource] re-filters the result regardless —
 * see [hasHiddenOrSystemSegment].
 */
interface FolderPageProvider {
    /** Every entry name in the tree, recursively (the source filters non-images and sorts). */
    fun listNames(): List<String>

    /** Opens the named entry for reading. */
    fun open(name: String): InputStream
}
