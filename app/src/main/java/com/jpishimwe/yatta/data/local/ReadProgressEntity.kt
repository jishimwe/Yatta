package com.jpishimwe.yatta.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Per-comic read progress. Keyed by [comicHash] (the `comicIdFor(uri)` value) rather than a
 * `Comic.id` foreign key so the reader can persist progress for a comic that hasn't been scanned
 * into the library yet (ad-hoc picker opens). [ComicEntity.comicHash] links a scanned comic to its
 * progress row post-scan.
 */
@Entity(tableName = "read_progress")
data class ReadProgressEntity(
    @PrimaryKey @ColumnInfo(name = "comic_hash") val comicHash: String,
    val page: Int,
    @ColumnInfo(name = "reading_mode") val readingMode: String,
    val direction: String,
    @ColumnInfo(name = "fit_mode") val fitMode: String,
    val completed: Boolean,
    @ColumnInfo(name = "last_read_at") val lastReadAt: Long,
    /**
     * True only when the user explicitly chose [readingMode] via the reader's mode picker. A merely
     * persisted mode (the default that rode along with page progress) leaves this false, so the
     * window-width spread⇄single default can still apply. See `resolveReadingMode` / Pillar A.
     */
    @ColumnInfo(
        name = "reading_mode_pinned",
        defaultValue = "0",
    ) val readingModePinned: Boolean = false,
    /**
     * True only when the user explicitly chose [direction] via the reader chrome's direction
     * toggle (`ReaderEvent.SetDirection`). A merely persisted direction (the value that rode along
     * with page progress, or the placeholder `markComicRead` fabricates) leaves this false, so the
     * series / `ComicInfo.xml` chain can still apply. See `resolveReadingDirection` and the
     * reading-direction-resolution plan's D1/D2 — the parallel of [readingModePinned] for direction.
     */
    @ColumnInfo(
        name = "direction_pinned",
        defaultValue = "0",
    ) val directionPinned: Boolean = false,
)
