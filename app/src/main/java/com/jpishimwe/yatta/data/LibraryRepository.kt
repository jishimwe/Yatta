package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.metadata.TextNormalizer
import com.jpishimwe.yatta.data.scan.CoverThumbnailStore
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.RelinkResult
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.toLockedFields
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LibraryRepository
    @Inject
    constructor(
        private val libraryDao: LibraryDao,
        private val seriesDao: SeriesDao,
        private val comicDao: ComicDao,
        private val readProgressDao: ReadProgressDao,
        private val coverThumbnailStore: CoverThumbnailStore,
    ) {
        suspend fun addLibraryRoot(
            rootUri: String,
            displayName: String,
        ): Long = libraryDao.addLibraryRootIdempotent(rootUri, displayName)

        /** Removes the library entry; FK cascade removes its series/comics/covers. Never touches
         * the user's files on disk. */
        suspend fun removeLibrary(id: Long) {
            libraryDao.deleteById(id)
        }

        /** Re-points a root in place without cascading away series, comics, locks, or progress. */
        suspend fun relinkLibrary(
            id: Long,
            newRootUri: String,
            displayName: String,
        ): RelinkResult = libraryDao.relinkLibraryRoot(id, newRootUri, displayName)

        fun getLibraries(): Flow<List<Library>> =
            libraryDao.getAll().map { entities ->
                entities.map { Library(it.id, it.rootUri, it.displayName, it.addedAt) }
            }

        fun getSeriesForLibrary(libraryId: Long): Flow<List<Series>> =
            seriesDao.getSeriesWithStatsForLibrary(libraryId).map { list ->
                list.map { it.toDomain() }
            }

        fun getComicsForSeries(seriesId: Long): Flow<List<ComicWithProgress>> =
            comicDao.getComicsWithProgressForSeries(seriesId).map { list ->
                list.map { it.toDomain() }
            }

        /** Union of series across every root, sorted by name — the library grid's v1 flat view. */
        fun getAllSeries(): Flow<List<Series>> =
            seriesDao.getAllSeriesWithStats().map { list -> list.map { it.toDomain() } }

        fun searchAllSeries(query: String): Flow<List<Series>> =
            seriesDao.searchAllSeriesWithStats(query.lowercase()).map { list ->
                list.map { it.toDomain() }
            }

        fun getAllContinueReading(limit: Int = 20): Flow<List<ComicWithProgress>> =
            comicDao.getAllInProgressComics(limit).map { list -> list.map { it.toDomain() } }

        fun getAllRecentlyAdded(limit: Int = 20): Flow<List<ComicWithProgress>> =
            comicDao.getAllRecentlyAddedComics(limit).map { list -> list.map { it.toDomain() } }

        suspend fun getLibraryById(id: Long): Library? =
            libraryDao.getById(id)?.let { Library(it.id, it.rootUri, it.displayName, it.addedAt) }

        /** Per-root comic/series counts for the Manage Libraries sheet (task 20). */
        fun getLibraryStats(libraryId: Long): Flow<LibraryStats> =
            combine(
                comicDao.getComicCountForLibrary(libraryId),
                seriesDao.getSeriesCountForLibrary(libraryId),
            ) { comicCount, seriesCount -> LibraryStats(comicCount, seriesCount) }

        /** Resolves the library a series lives under — used to target write-back/convert/rescan at
         * the comic's own root now that a second root can exist (`Comic.seriesId → Series.libraryId
         * → Library`). */
        suspend fun getLibraryForSeries(seriesId: Long): Library? {
            val series = seriesDao.getById(seriesId) ?: return null
            return getLibraryById(series.libraryId)
        }

        suspend fun getComicByUri(uri: String): Comic? = comicDao.getByUri(uri)?.toDomain()

        /** One-shot `series.reading_direction`, for the reader's open-time direction resolution.
         *  A one-shot (not the `getSeriesById` Flow) because the reader resolves direction once per
         *  open. */
        suspend fun getSeriesDirection(seriesId: Long): ReadingDirection? =
            seriesDao
                .getById(seriesId)
                ?.readingDirection
                ?.let { runCatching { ReadingDirection.valueOf(it) }.getOrNull() }

        fun getComicWithProgressById(comicId: Long): Flow<ComicWithProgress?> =
            comicDao.getComicWithProgressById(comicId).map { it?.toDomain() }

        fun getSeriesById(seriesId: Long): Flow<Series?> =
            seriesDao.getSeriesWithStatsById(seriesId).map { it?.toDomain() }

        suspend fun getContentSignatureFor(uri: String): Long? =
            comicDao.getContentSignatureByUri(uri)

        /** Raw comma-joined [MetadataField] names — see [toLockedFields] for parsed form (D3). */
        suspend fun getLockedFields(comicId: Long): String =
            comicDao.getLockedFields(comicId).orEmpty()

        suspend fun setLockedFields(
            comicId: Long,
            lockedFields: String,
        ) = comicDao.setLockedFields(comicId, lockedFields)

        /** Parsed locked-fields set per comic for a whole series, in one query — the match review
         * grid's "which volumes have locks" without an N+1 per-row Room read. */
        suspend fun getLockedFieldsForSeries(seriesId: Long): Map<Long, Set<MetadataField>> =
            comicDao
                .getLockedFieldsForSeries(seriesId)
                .associate { it.comicId to it.lockedFields.toLockedFields() }

        /** The series' `SeriesMetadata` from its last confirmed match, as JSON — null until one has
         * happened (D4). The combined comic sheet deserializes this for reset-to-fetched. */
        suspend fun getFetchedJson(seriesId: Long): String? =
            seriesDao.getById(seriesId)?.fetchedJson

        /**
         * The single deserialization path for `series.fetched_json` — the sheets and both heroes go
         * through here rather than each decoding the column themselves.
         */
        suspend fun getFetchedMetadata(seriesId: Long): SeriesMetadata? =
            decodeFetchedSeriesMetadata(runCatching { getFetchedJson(seriesId) }.getOrNull())

        suspend fun upsertSeries(
            libraryId: Long,
            name: String,
            readingDirection: String?,
        ): Long =
            seriesDao.upsertSeries(libraryId, TextNormalizer.fold(name), name, readingDirection)

        suspend fun upsertComic(
            seriesId: Long,
            fileUri: String,
            comicHash: String,
            format: String,
            pageCount: Int,
            title: String?,
            seriesName: String?,
            issueNumber: Float?,
            contentSignature: Long,
            numberKind: String? = null,
            year: Int? = null,
            edition: String? = null,
        ): Long =
            comicDao.upsertComicRow(
                seriesId = seriesId,
                fileUri = fileUri,
                comicHash = comicHash,
                format = format,
                pageCount = pageCount,
                title = title,
                seriesName = seriesName,
                issueNumber = issueNumber,
                contentSignature = contentSignature,
                numberKind = numberKind,
                year = year,
                edition = edition,
            )

        suspend fun updateCoverThumb(
            comicId: Long,
            path: String,
        ) {
            comicDao.updateCoverThumb(comicId, path)
        }

        suspend fun setSeriesCover(
            seriesId: Long,
            comicId: Long,
        ) {
            seriesDao.setCoverComicId(seriesId, comicId)
        }

        /**
         * Settings' cover-thumbnail Clear (settings-truth-plan D4) — deletes every thumbnail file
         * then nulls every comic's `cover_thumb_path`, in that order, so a mid-operation failure
         * never leaves Room pointing at a file that's already gone (a rescan heals either ordering,
         * but files-then-column is the one that can't produce a dangling reference).
         */
        suspend fun clearCoverThumbnails() {
            coverThumbnailStore.clear()
            comicDao.clearAllCoverThumbPaths()
        }

        suspend fun markComicRead(
            comicHash: String,
            pageCount: Int,
        ) = readProgressDao.markComicCompleted(comicHash, pageCount)

        /** Clears [comicHash]'s progress row entirely — "unread" has no partial state to keep. */
        suspend fun markComicUnread(comicHash: String) {
            readProgressDao.deleteByHash(comicHash)
        }

        suspend fun markSeriesRead(seriesId: Long) {
            getComicsForSeries(seriesId).first().forEach {
                markComicRead(it.comic.comicHash, it.comic.pageCount)
            }
        }

        suspend fun markSeriesUnread(seriesId: Long) {
            getComicsForSeries(seriesId).first().forEach { markComicUnread(it.comic.comicHash) }
        }

        suspend fun updateComicAfterMetadataWriteBack(
            comicId: Long,
            seriesName: String,
            issueNumber: Float?,
        ) {
            comicDao.updateAfterMetadataWriteBack(comicId, seriesName, issueNumber)
        }

        /** Full-form persist for the comic sheet's manual edit path (#61) — see
         * [ComicDao.updateFullMetadata]'s doc for why this is separate from
         * [updateComicAfterMetadataWriteBack]. */
        suspend fun updateComicFullMetadata(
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
        ) {
            comicDao.updateFullMetadata(
                comicId = comicId,
                title = title,
                seriesName = seriesName,
                issueNumber = issueNumber,
                volume = volume,
                summary = summary,
                writer = writer,
                penciller = penciller,
                genre = genre,
                publisher = publisher,
                metadataYear = metadataYear,
                readingDirection = readingDirection,
                pendingWriteback = pendingWriteback,
            )
        }

        suspend fun reconcileSeriesMetadata(
            seriesId: Long,
            libraryId: Long,
            canonicalName: String,
            readingDirection: String?,
            mangadexId: String,
            metadataSource: String,
            summary: String?,
            status: String?,
            fetchedJson: String,
        ): Long =
            reconcileSeriesMetadataInDb(
                seriesDao = seriesDao,
                comicDao = comicDao,
                seriesId = seriesId,
                libraryId = libraryId,
                canonicalName = canonicalName,
                readingDirection = readingDirection,
                mangadexId = mangadexId,
                metadataSource = metadataSource,
                summary = summary,
                status = status,
                fetchedJson = fetchedJson,
            )
    }
