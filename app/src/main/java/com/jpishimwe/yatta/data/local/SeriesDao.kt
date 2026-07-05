package com.jpishimwe.yatta.data.local

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class SeriesWithStats(
    @ColumnInfo(name = "id") val seriesId: Long,
    @ColumnInfo(name = "library_id") val libraryId: Long,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "reading_direction") val readingDirection: String?,
    @ColumnInfo(name = "cover_comic_id") val coverComicId: Long?,
    @ColumnInfo(name = "cover_thumb") val coverThumbPath: String?,
    @ColumnInfo(name = "comic_count") val comicCount: Int,
    @ColumnInfo(name = "started_count") val startedCount: Int,
    @ColumnInfo(name = "completed_count") val completedCount: Int,
    val summary: String?,
    val status: String?,
)

@Dao
interface SeriesDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(series: SeriesEntity): Long

    @Update
    suspend fun update(series: SeriesEntity)

    @Query("SELECT * FROM series WHERE library_id = :libraryId AND name_key = :nameKey LIMIT 1")
    suspend fun getByNameKey(
        libraryId: Long,
        nameKey: String,
    ): SeriesEntity?

    @Query("SELECT * FROM series WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): SeriesEntity?

    @Query(
        """
        SELECT s.id, s.library_id, s.name, s.name_key, s.reading_direction, s.cover_comic_id,
               s.summary, s.status,
               COALESCE(
                 (SELECT ic.cover_thumb_path
                    FROM comics ic
                    JOIN read_progress irp ON irp.comic_hash = ic.comic_hash
                   WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0
                   ORDER BY irp.last_read_at DESC
                   LIMIT 1),
                 cover_c.cover_thumb_path
               ) AS cover_thumb,
               COUNT(DISTINCT c.id) AS comic_count,
               SUM(CASE WHEN rp.comic_hash IS NOT NULL AND (rp.page > 0 OR rp.completed = 1)
                        THEN 1 ELSE 0 END) AS started_count,
               SUM(CASE WHEN rp.completed = 1 THEN 1 ELSE 0 END) AS completed_count
        FROM series s
        LEFT JOIN comics cover_c ON cover_c.id = s.cover_comic_id
        LEFT JOIN comics c ON c.series_id = s.id
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE s.id = :seriesId
        GROUP BY s.id
        """,
    )
    fun getSeriesWithStatsById(seriesId: Long): kotlinx.coroutines.flow.Flow<SeriesWithStats?>

    @Query("SELECT * FROM series WHERE library_id = :libraryId ORDER BY name_key ASC")
    fun getSeriesForLibrary(libraryId: Long): Flow<List<SeriesEntity>>

    @Query("UPDATE series SET cover_comic_id = :comicId WHERE id = :seriesId")
    suspend fun setCoverComicId(
        seriesId: Long,
        comicId: Long,
    )

    @Query(
        """
        SELECT s.id, s.library_id, s.name, s.name_key, s.reading_direction, s.cover_comic_id,
               s.summary, s.status,
               COALESCE(
                 (SELECT ic.cover_thumb_path
                    FROM comics ic
                    JOIN read_progress irp ON irp.comic_hash = ic.comic_hash
                   WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0
                   ORDER BY irp.last_read_at DESC
                   LIMIT 1),
                 cover_c.cover_thumb_path
               ) AS cover_thumb,
               COUNT(DISTINCT c.id) AS comic_count,
               SUM(CASE WHEN rp.comic_hash IS NOT NULL AND (rp.page > 0 OR rp.completed = 1)
                        THEN 1 ELSE 0 END) AS started_count,
               SUM(CASE WHEN rp.completed = 1 THEN 1 ELSE 0 END) AS completed_count
        FROM series s
        LEFT JOIN comics cover_c ON cover_c.id = s.cover_comic_id
        LEFT JOIN comics c ON c.series_id = s.id
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE s.library_id = :libraryId
        GROUP BY s.id
        HAVING COUNT(DISTINCT c.id) > 0
        ORDER BY s.name_key ASC
        """,
    )
    fun getSeriesWithStatsForLibrary(libraryId: Long): Flow<List<SeriesWithStats>>

    @Query(
        """
        SELECT s.id, s.library_id, s.name, s.name_key, s.reading_direction, s.cover_comic_id,
               s.summary, s.status,
               COALESCE(
                 (SELECT ic.cover_thumb_path
                    FROM comics ic
                    JOIN read_progress irp ON irp.comic_hash = ic.comic_hash
                   WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0
                   ORDER BY irp.last_read_at DESC
                   LIMIT 1),
                 cover_c.cover_thumb_path
               ) AS cover_thumb,
               COUNT(DISTINCT c.id) AS comic_count,
               SUM(CASE WHEN rp.comic_hash IS NOT NULL AND (rp.page > 0 OR rp.completed = 1)
                        THEN 1 ELSE 0 END) AS started_count,
               SUM(CASE WHEN rp.completed = 1 THEN 1 ELSE 0 END) AS completed_count
        FROM series s
        LEFT JOIN comics cover_c ON cover_c.id = s.cover_comic_id
        LEFT JOIN comics c ON c.series_id = s.id
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE s.library_id = :libraryId AND s.name_key LIKE '%' || :query || '%'
        GROUP BY s.id
        HAVING COUNT(DISTINCT c.id) > 0
        ORDER BY s.name_key ASC
        """,
    )
    fun searchSeriesWithStats(
        libraryId: Long,
        query: String,
    ): Flow<List<SeriesWithStats>>

    @Query(
        """
        SELECT s.id, s.library_id, s.name, s.name_key, s.reading_direction, s.cover_comic_id,
               s.summary, s.status,
               COALESCE(
                 (SELECT ic.cover_thumb_path
                    FROM comics ic
                    JOIN read_progress irp ON irp.comic_hash = ic.comic_hash
                   WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0
                   ORDER BY irp.last_read_at DESC
                   LIMIT 1),
                 cover_c.cover_thumb_path
               ) AS cover_thumb,
               COUNT(DISTINCT c.id) AS comic_count,
               SUM(CASE WHEN rp.comic_hash IS NOT NULL AND (rp.page > 0 OR rp.completed = 1)
                        THEN 1 ELSE 0 END) AS started_count,
               SUM(CASE WHEN rp.completed = 1 THEN 1 ELSE 0 END) AS completed_count
        FROM series s
        LEFT JOIN comics cover_c ON cover_c.id = s.cover_comic_id
        LEFT JOIN comics c ON c.series_id = s.id
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        GROUP BY s.id
        HAVING COUNT(DISTINCT c.id) > 0
        ORDER BY s.name_key ASC
        """,
    )
    fun getAllSeriesWithStats(): Flow<List<SeriesWithStats>>

    @Query(
        """
        SELECT s.id, s.library_id, s.name, s.name_key, s.reading_direction, s.cover_comic_id,
               s.summary, s.status,
               COALESCE(
                 (SELECT ic.cover_thumb_path
                    FROM comics ic
                    JOIN read_progress irp ON irp.comic_hash = ic.comic_hash
                   WHERE ic.series_id = s.id AND irp.completed = 0 AND irp.page > 0
                   ORDER BY irp.last_read_at DESC
                   LIMIT 1),
                 cover_c.cover_thumb_path
               ) AS cover_thumb,
               COUNT(DISTINCT c.id) AS comic_count,
               SUM(CASE WHEN rp.comic_hash IS NOT NULL AND (rp.page > 0 OR rp.completed = 1)
                        THEN 1 ELSE 0 END) AS started_count,
               SUM(CASE WHEN rp.completed = 1 THEN 1 ELSE 0 END) AS completed_count
        FROM series s
        LEFT JOIN comics cover_c ON cover_c.id = s.cover_comic_id
        LEFT JOIN comics c ON c.series_id = s.id
        LEFT JOIN read_progress rp ON rp.comic_hash = c.comic_hash
        WHERE s.name_key LIKE '%' || :query || '%'
        GROUP BY s.id
        HAVING COUNT(DISTINCT c.id) > 0
        ORDER BY s.name_key ASC
        """,
    )
    fun searchAllSeriesWithStats(query: String): Flow<List<SeriesWithStats>>

    @Transaction
    suspend fun upsertSeries(
        libraryId: Long,
        nameKey: String,
        name: String,
        readingDirection: String?,
    ): Long {
        val existing = getByNameKey(libraryId, nameKey)
        return if (existing == null) {
            insert(
                SeriesEntity(
                    libraryId = libraryId,
                    name = name,
                    nameKey = nameKey,
                    readingDirection = readingDirection,
                ),
            )
        } else {
            update(
                existing.copy(
                    name = name,
                    readingDirection = readingDirection ?: existing.readingDirection,
                ),
            )
            existing.id
        }
    }
}
