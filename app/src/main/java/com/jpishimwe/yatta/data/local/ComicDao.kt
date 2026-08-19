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
    @ColumnInfo(name = "number_kind") val numberKind: String? = null,
    @ColumnInfo(name = "year") val year: Int? = null,
    @ColumnInfo(name = "edition") val edition: String? = null,
    @ColumnInfo(name = "volume") val volume: Int? = null,
    @ColumnInfo(name = "summary") val summary: String? = null,
    @ColumnInfo(name = "writer") val writer: String? = null,
    @ColumnInfo(name = "penciller") val penciller: String? = null,
    @ColumnInfo(name = "genre") val genre: String? = null,
    @ColumnInfo(name = "publisher") val publisher: String? = null,
    @ColumnInfo(name = "metadata_year") val metadataYear: Int? = null,
    @ColumnInfo(name = "metadata_reading_direction") val metadataReadingDirection: String? = null,
    @ColumnInfo(name = "metadata_pending_writeback") val metadataPendingWriteback: Boolean = false,
    @ColumnInfo(name = "added_at") val addedAt: Long,
    @ColumnInfo(name = "rp_page") val progressPage: Int?,
    @ColumnInfo(name = "rp_mode") val progressMode: String?,
    @ColumnInfo(name = "rp_dir") val progressDir: String?,
    @ColumnInfo(name = "rp_fit") val progressFit: String?,
    @ColumnInfo(name = "rp_completed") val progressCompleted: Boolean?,
    @ColumnInfo(name = "rp_last_read") val progressLastReadAt: Long?,
)

data class ComicLockedFieldsRow(
    @ColumnInfo(name = "id") val comicId: Long,
    @ColumnInfo(name = "locked_fields") val lockedFields: String,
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

    /** Nulls every comic's `cover_thumb_path` app-wide (settings-truth-plan D4, task 2) — pairs with
     * [com.jpishimwe.yatta.data.scan.CoverThumbnailStore.clear] so a deleted thumbnail file can never
     * leave a dangling path behind; the next scan re-extracts. App-wide rather than per-library:
     * open question 2 in the plan defaults to app-wide, leaving a per-root variant for the Library
     * group in a later pass if it's ever worth the extra query. */
    @Query("UPDATE comics SET cover_thumb_path = NULL")
    suspend fun clearAllCoverThumbPaths()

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

    /** Full-form persist for the comic sheet's manual edit path (#61) — every field the sheet's form
     * models, overwritten unconditionally, nulls included (a blanked field is a real edit, not a
     * no-op). Deliberately separate from [updateAfterMetadataWriteBack]: that one's `COALESCE` on
     * `issue_number` exists for [com.jpishimwe.yatta.data.scan.MetadataWriteWorker]'s series-only
     * batch applies, which have no data for the other nine fields and must never touch them.
     * [pendingWriteback] is `false` after the archive write actually succeeds (file now agrees with
     * Room; the file stays ground truth on the next load) and `true` after a
     * [com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult.SkippedByPreference] skip (Room is
     * the only place holding this edit and must outrank the stale file parse next time). */
    @Query(
        """
        UPDATE comics
           SET title = :title,
               series_name = :seriesName,
               issue_number = :issueNumber,
               volume = :volume,
               summary = :summary,
               writer = :writer,
               penciller = :penciller,
               genre = :genre,
               publisher = :publisher,
               metadata_year = :metadataYear,
               metadata_reading_direction = :readingDirection,
               metadata_pending_writeback = :pendingWriteback
         WHERE id = :comicId
        """,
    )
    suspend fun updateFullMetadata(
        comicId: Long,
        title: String?,
        seriesName: String,
        issueNumber: Float?,
        volume: Int?,
        summary: String?,
        writer: String?,
        penciller: String?,
        genre: String?,
        publisher: String?,
        metadataYear: Int?,
        readingDirection: String?,
        pendingWriteback: Boolean,
    )

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number,
               c.number_kind, c.year, c.edition, c.added_at,
               c.volume, c.summary, c.writer, c.penciller, c.genre, c.publisher,
               c.metadata_year, c.metadata_reading_direction, c.metadata_pending_writeback,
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
               c.cover_thumb_path, c.title, c.series_name, c.issue_number,
               c.number_kind, c.year, c.edition, c.added_at,
               c.volume, c.summary, c.writer, c.penciller, c.genre, c.publisher,
               c.metadata_year, c.metadata_reading_direction, c.metadata_pending_writeback,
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

    /** One query for every comic's locks under a series (match-review-diff plan) — the match review
     * grid needs this per volume, and N individual [getLockedFields] round-trips would be an
     * N+1 pattern for a batch that can run to dozens of volumes. */
    @Query("SELECT id, locked_fields FROM comics WHERE series_id = :seriesId")
    suspend fun getLockedFieldsForSeries(seriesId: Long): List<ComicLockedFieldsRow>

    @Query("SELECT COUNT(*) FROM comics WHERE series_id = :seriesId")
    suspend fun countForSeries(seriesId: Long): Int

    @Query("SELECT * FROM comics WHERE series_id = :seriesId ORDER BY issue_number ASC, title ASC")
    fun getComicsForSeries(seriesId: Long): Flow<List<ComicEntity>>

    /** Comics have no `library_id` of their own — only their series does — so this counts through
     * the join (Manage Libraries sheet's per-root facts, polish-18 task 20). */
    @Query(
        """
        SELECT COUNT(*) FROM comics c
        JOIN series s ON s.id = c.series_id
        WHERE s.library_id = :libraryId
        """,
    )
    fun getComicCountForLibrary(libraryId: Long): Flow<Int>

    @Query(
        """
        SELECT c.id, c.series_id, c.file_uri, c.comic_hash, c.format, c.page_count,
               c.cover_thumb_path, c.title, c.series_name, c.issue_number,
               c.number_kind, c.year, c.edition, c.added_at,
               c.volume, c.summary, c.writer, c.penciller, c.genre, c.publisher,
               c.metadata_year, c.metadata_reading_direction, c.metadata_pending_writeback,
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
               c.cover_thumb_path, c.title, c.series_name, c.issue_number,
               c.number_kind, c.year, c.edition, c.added_at,
               c.volume, c.summary, c.writer, c.penciller, c.genre, c.publisher,
               c.metadata_year, c.metadata_reading_direction, c.metadata_pending_writeback,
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
                    // These three were absent from the update branch, so they could only ever be
                    // written by the insert above — a comic already in the library never received a
                    // number kind, year or edition again, no matter how many times it was rescanned.
                    // Rows that predate the columns therefore stayed null permanently (observed on
                    // device: 329 of 329 with a null number_kind), which silently degraded everything
                    // that routes on the kind: the hero's numeral, VolumeMatcher's volume-vs-chapter
                    // buckets, ComicNameFormatter's digit padding.
                    //
                    // `?:` rather than a straight overwrite, matching the fields above: a scan that
                    // couldn't determine a value must not erase one that is already stored.
                    numberKind = entity.numberKind ?: existing.numberKind,
                    year = entity.year ?: existing.year,
                    edition = entity.edition ?: existing.edition,
                ),
            )
            existing.id
        }
    }
}
