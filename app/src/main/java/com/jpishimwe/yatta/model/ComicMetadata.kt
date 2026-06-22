package com.jpishimwe.yatta.model

/**
 * Intentionally thin in Phase 1 (page count, optional title, optional reading direction). The rich
 * `ComicInfo.xml` model lands in Phase 2; this field set is **additive** so it won't break the
 * [ComicSource][com.jpishimwe.yatta.reader.ComicSource] contract.
 *
 * [readingDirection] is populated only when cheaply known (e.g. a ComicInfo `Manga` field read while
 * the archive is already open); `null` means "unknown — fall back to the per-comic manual setting".
 */
data class ComicMetadata(
    val pageCount: Int,
    val title: String? = null,
    val readingDirection: ReadingDirection? = null,
)
