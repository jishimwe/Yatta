package com.jpishimwe.yatta.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "comics",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["series_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("series_id"),
        Index(value = ["file_uri"], unique = true),
        Index(value = ["comic_hash"], unique = true),
    ],
)
data class ComicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "series_id") val seriesId: Long,
    @ColumnInfo(name = "file_uri") val fileUri: String,
    @ColumnInfo(name = "comic_hash") val comicHash: String,
    val format: String,
    @ColumnInfo(name = "page_count") val pageCount: Int,
    @ColumnInfo(name = "cover_thumb_path") val coverThumbPath: String? = null,
    val title: String? = null,
    @ColumnInfo(name = "series_name") val seriesName: String? = null,
    @ColumnInfo(name = "issue_number") val issueNumber: Float? = null,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    /** file byte-size for archives; image-child count for folder-comics. */
    @ColumnInfo(name = "content_signature") val contentSignature: Long,
    /** Comma-joined [com.jpishimwe.yatta.model.MetadataField] names shielded from the next
     * auto-fetch overlay (D3, unified-modals) — policy, not file content, so it lives here rather
     * than in `ComicInfo.xml`. Empty string = nothing locked. */
    @ColumnInfo(name = "locked_fields", defaultValue = "") val lockedFields: String = "",
    @ColumnInfo(name = "number_kind") val numberKind: String? = null,
    @ColumnInfo(name = "year") val year: Int? = null,
    @ColumnInfo(name = "edition") val edition: String? = null,
    /** Manual-edit mirrors of `ComicInfo.xml` fields the comic sheet's form models but that have no
     * other home in `comics` (#61) — populated only by [com.jpishimwe.yatta.ui.comic.ComicSheetViewModel.save],
     * never by a scan. `metadataYear`/`metadataReadingDirection` are deliberately distinct from
     * [year] (name-parser-derived) and from `read_progress.direction` (reader page-turn resolution). */
    val volume: Int? = null,
    val summary: String? = null,
    val writer: String? = null,
    val penciller: String? = null,
    val genre: String? = null,
    val publisher: String? = null,
    @ColumnInfo(name = "metadata_year") val metadataYear: Int? = null,
    @ColumnInfo(name = "metadata_reading_direction") val metadataReadingDirection: String? = null,
    /** True when this row is ahead of its file — a save's archive write was withheld by the
     * write-consent toggle, so Room (not the stale file re-parse) must win in the sheet's merge. */
    @ColumnInfo(name = "metadata_pending_writeback", defaultValue = "0")
    val metadataPendingWriteback: Boolean = false,
)
