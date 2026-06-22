package com.jpishimwe.yatta.reader.source

import java.io.InputStream

/**
 * Supplies the raw page byte-streams of a folder comic. Abstracted so [FolderComicSource] stays
 * Android-free and unit-testable: production enumerates a SAF tree URI via `ContentResolver`, tests
 * wrap a real directory. Names are raw (unfiltered/unsorted) — the source filters to images and
 * natural-sorts.
 */
interface FolderPageProvider {
    /** All child entry names in the folder (the source filters non-images and sorts). */
    fun listNames(): List<String>

    /** Opens the named entry for reading. */
    fun open(name: String): InputStream
}
