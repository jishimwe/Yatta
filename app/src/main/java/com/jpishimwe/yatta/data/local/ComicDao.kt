package com.jpishimwe.yatta.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class ComicWithProgressData(
    @ColumnInfo(name = "id") val comicId: Long,
    @ColumnInfo(name = "series_id") val seriesId: Long,
    @ColumnInfo(name = "file_uri") val fileUri: String,
    @ColumnInfo(name = "comic_hash") val comicHash: String,
    @ColumnInfo(name = "format") val format: String,
    @ColumnInfo(name = "page_count") val pageCount: Int,
    @ColumnInfo(name = "cover_thumb_path") val coverThumbPath: String?,
    @ColumnInfo(name = "title") val title: String?,
    @ColumnInfo(name = "series_name") val seriesName: String?,
    @ColumnInfo(name = "issue_number") val issueNumber: Float?,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "rp_page") val progressPage: Int?,
    @ColumnInfo(name = "rp_mode") val progressMode: String?,
    @ColumnInfo(name = "rp_dir") val progressDir: String?,
    @ColumnInfo(name = "rp_fit") val progressFit: String?,
    @ColumnInfo(name = "rp_completed") val progressCompleted: Boolean?,
    @ColumnInfo(name = "rp_last_read") val progressLastReadAt: Long?,
)

@Dao
interface ComicDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(comic: ComicEntity): Long

    @Update
    suspend fun update(comic: ComicEntity)

    @Query("SELECT * FROM comics WHERE file_uri = :uri LIMIT 1")
    suspend fun getByUri(uri: String): ComicEntity?

    @Query("SELECT * FROM comics WHERE comic_hash = :hash LIMIT 1")
    suspend fun getByHash(hash: String): ComicEntity?

    @Query("UPDATE comics SET cover_thumb_path = :path WHERE id = :comicId")
    suspend fun updateCoverThumb(
        comicId: Long,
        path: String,
    )

    /** All comics under [oldSeriesId] move to [newSeriesId] — used when a metadata write-back rename
     * collides with an existing series row (see `LibraryRepository.reconcileSeriesMetadata`). */
    @Query("UPDATE comics SET series_id = :newSeriesId WHERE series_id = :oldSeriesId")
    suspend fun reassignSeriesId(
        oldSeriesId: Long,
        newSeriesId: Long,
    )

    /** Renames every comic under [seriesId] to the canonical [seriesName] after a metadata write-back
     * — including entries the user *skipped* in the match review (whose files weren't rewritten). The
     * next scan reuses this stored name for unchanged files, so they regroup under the canonical
     * series instead of spawning a duplicate row from their old parsed name. */
    @Query("UPDATE comics SET series_name = :seriesName WHERE series_id = :seriesId")
    suspend fun updateSeriesNameForSeriesId(
        seriesId: Long,
        seriesName: String,
    )

    /** [issueNumber] only overwrites when non-null — an unmatched/series-only write leaves it alone. */
    @Query(
        """
        UPDATE comics
           SET series_name = :seriesName,
               issue_number = COALESCE(:issueNumber, issue_number)
         WHERE id = :comicId
        """,
    )
    suspend fun updateAfterMetadataWriteBack(
        comicId: Long,
        seriesName: String,
        issueNumber: Float?,
    )

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number, c.added_at,
               rp.page AS rp_page, rp.reading_mode AS rp_mode, rp.direction AS rp_dir,
               rp.fit_mode AS rp_fit, rp.completed AS rp_completed, rp.last_read_at AS rp_last_read
        FROM comics c
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE c.series_id = :seriesId
        ORDER BY c.issue_number ASC NULLS LAST, c.title ASC
        """,
    )
    fun getComicsWithProgressForSeries(seriesId: Long): Flow<List<ComicWithProgressData>>

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number, c.added_at,
               rp.page AS rp_page, rp.reading_mode AS rp_mode, rp.direction AS rp_dir,
               rp.fit_mode AS rp_fit, rp.completed AS rp_completed, rp.last_read_at AS rp_last_read
        FROM comics c
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE c.id = :comicId
        LIMIT 1
        """,
    )
    fun getComicWithProgressById(comicId: Long): Flow<ComicWithProgressData?>

    @Query("SELECT content_signature FROM comics WHERE file_uri = :uri LIMIT 1")
    suspend fun getContentSignatureByUri(uri: String): Long?

    /** The comic's locked-fields set, comma-joined (D3) — see [ComicEntity.lockedFields]. */
    @Query("SELECT locked_fields FROM comics WHERE id = :comicId LIMIT 1")
    suspend fun getLockedFields(comicId: Long): String?

    @Query("UPDATE comics SET locked_fields = :lockedFields WHERE id = :comicId")
    suspend fun setLockedFields(
        comicId: Long,
        lockedFields: String,
    )

    @Query("SELECT * FROM comics WHERE series_id = :seriesId ORDER BY issue_number ASC, title ASC")
    fun getComicsForSeries(seriesId: Long): Flow<List<ComicEntity>>

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number, c.added_at,
               rp.page AS rp_page, rp.reading_mode AS rp_mode, rp.direction AS rp_dir,
               rp.fit_mode AS rp_fit, rp.completed AS rp_completed, rp.last_read_at AS rp_last_read
        FROM comics c
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        INNER JOIN series s ON s.id = c.series_id
        WHERE s.library_id = :libraryId
        ORDER BY c.added_at DESC
        LIMIT :limit
        """,
    )
    fun getRecentlyAddedComics(
        libraryId: Long,
        limit: Int,
    ): Flow<List<ComicWithProgressData>>

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number, c.added_at,
               rp.page AS rp_page, rp.reading_mode AS rp_mode, rp.direction AS rp_dir,
               rp.fit_mode AS rp_fit, rp.completed AS rp_completed, rp.last_read_at AS rp_last_read
        FROM comics c
        INNER JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        INNER JOIN series s ON s.id = c.series_id
        WHERE s.library_id = :libraryId
          AND rp.completed = 0
          AND rp.page > 0
        ORDER BY rp.last_read_at DESC
        LIMIT :limit
        """,
    )
    fun getInProgressComics(
        libraryId: Long,
        limit: Int,
    ): Flow<List<ComicWithProgressData>>

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number, c.added_at,
               rp.page AS rp_page, rp.reading_mode AS rp_mode, rp.direction AS rp_dir,
               rp.fit_mode AS rp_fit, rp.completed AS rp_completed, rp.last_read_at AS rp_last_read
        FROM comics c
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        ORDER BY c.added_at DESC
        LIMIT :limit
        """,
    )
    fun getAllRecentlyAddedComics(limit: Int): Flow<List<ComicWithProgressData>>

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number, c.added_at,
               rp.page AS rp_page, rp.reading_mode AS rp_mode, rp.direction AS rp_dir,
               rp.fit_mode AS rp_fit, rp.completed AS rp_completed, rp.last_read_at AS rp_last_read
        FROM comics c
        INNER JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE rp.completed = 0
          AND rp.page > 0
        ORDER BY rp.last_read_at DESC
        LIMIT :limit
        """,
    )
    fun getAllInProgressComics(limit: Int): Flow<List<ComicWithProgressData>>

    @Transaction
    suspend fun upsertComic(entity: ComicEntity): Long {
        val existing = getByUri(entity.fileUri)
        return if (existing == null) {
            insert(entity)
        } else {
            update(
                existing.copy(
                    seriesId = entity.seriesId,
                    comicHash = entity.comicHash,
                    format = entity.format,
                    pageCount = entity.pageCount,
                    title = entity.title ?: existing.title,
                    seriesName = entity.seriesName ?: existing.seriesName,
                    issueNumber = entity.issueNumber ?: existing.issueNumber,
                    contentSignature = entity.contentSignature,
                    updatedAt = entity.updatedAt,
                ),
            )
            existing.id
        }
    }
}
