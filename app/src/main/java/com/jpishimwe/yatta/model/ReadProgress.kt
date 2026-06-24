package com.jpishimwe.yatta.model

data class ReadProgress(
    val comicHash: String,
    val page: Int,
    val readingMode: ReadingMode,
    val direction: ReadingDirection,
    val fitMode: FitMode,
    val completed: Boolean,
    val lastReadAt: Long,
)

data class ComicWithProgress(
    val comic: Comic,
    val progress: ReadProgress?,
) {
    val progressFraction: Float
        get() {
            val p = progress ?: return 0f
            if (p.completed) return 1f
            if (comic.pageCount <= 0) return 0f
            return (p.page.toFloat() / comic.pageCount).coerceIn(0f, 1f)
        }
}
