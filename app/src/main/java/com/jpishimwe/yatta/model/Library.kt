package com.jpishimwe.yatta.model

data class Library(
    val id: Long,
    val rootUri: String,
    val displayName: String,
    val addedAt: Long,
)

/** Per-root facts for the Manage Libraries sheet (polish-18 task 20) — the only information that
 * makes "remove this root" an answerable question. */
data class LibraryStats(
    val comicCount: Int,
    val seriesCount: Int,
)
