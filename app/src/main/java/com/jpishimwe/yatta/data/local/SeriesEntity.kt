package com.jpishimwe.yatta.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "series",
    foreignKeys = [
        ForeignKey(
            entity = LibraryEntity::class,
            parentColumns = ["id"],
            childColumns = ["library_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("library_id"),
        Index(value = ["library_id", "name_key"], unique = true),
    ],
)
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "library_id") val libraryId: Long,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "reading_direction") val readingDirection: String? = null,
    @ColumnInfo(name = "cover_comic_id") val coverComicId: Long? = null,
    /** MangaDex series id this row was matched to (metadata-fetch); null until a match is confirmed. */
    @ColumnInfo(name = "mangadex_id") val mangadexId: String? = null,
    /** Provider name the match came from, e.g. `"MangaDex"`; null until a match is confirmed. */
    @ColumnInfo(name = "metadata_source") val metadataSource: String? = null,
    val summary: String? = null,
    val status: String? = null,
)
