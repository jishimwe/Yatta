package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.ComicEntity
import com.jpishimwe.yatta.data.local.ComicWithProgressData
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.LibraryEntity
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.ReadProgressEntity
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.SeriesWithStats
import com.jpishimwe.yatta.data.scan.CoverThumbnailStore
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.Library
import com.jpishimwe.yatta.model.LibraryStats
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.RelinkResult
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.toLockedFields
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * `series.fetched_json` is a blob this app wrote, possibly at a different version than the one
 * reading it — [Json.ignoreUnknownKeys] so a column written by a newer build (one more metadata
 * field) degrades to the fields this build knows, instead of failing the whole decode and silently
 * showing an unmatched series. Matches `NetworkModule`'s own configuration.
 */
private val fetchedJsonCodec = Json { ignoreUnknownKeys = true }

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
        ): Long {
            // Multi-root: adding a folder appends a root, still idempotent on the same URI.
            val existing = libraryDao.getByUri(rootUri)
            if (existing != null) return existing.id
            return libraryDao.insert(
                LibraryEntity(
                    rootUri = rootUri,
                    displayName = displayName,
                    addedAt = System.currentTimeMillis(),
                ),
            )
        }

        /** Removes the library entry; FK cascade removes its series/comics/covers. Never touches
         * the user's files on disk. */
        suspend fun removeLibrary(id: Long) {
            libraryDao.deleteById(id)
        }

        /**
         * Re-points a root that lost its SAF grant at a freshly picked tree, keeping the row's id so
         * its series, comics, locks and read progress stay attached. **Never** remove-and-re-add:
         * `removeLibrary` cascades and would destroy all of it.
         *
         * Re-picking the *same* folder is the common case and lands here as a no-op update — the URI
         * is byte-identical, so every `comics.file_uri` and `comic_hash` still matches and the
         * library is valid the moment the grant returns. A *different* URI relinks the root fine,
         * but the comics beneath it still carry their old URIs until a rescan; their read progress
         * is keyed on a hash of those URIs and does not survive the change (see
         * [[comic-identity-plan]], which fixes exactly that).
         */
        suspend fun relinkLibrary(
            id: Long,
            newRootUri: String,
            displayName: String,
        ): RelinkResult {
            val target = libraryDao.getById(id) ?: return RelinkResult.NotFound
            if (target.rootUri == newRootUri) {
                // Same folder re-picked: the row needs nothing, the grant is what changed.
                return RelinkResult.Success
            }
            // `libraries.root_uri` is uniquely indexed, so re-pointing one root at another's folder
            // would throw. Report it instead — silently merging two roots is not this action's job.
            val clash = libraryDao.getByUri(newRootUri)
            if (clash != null) return RelinkResult.AlreadyLinked(clash.displayName)
            libraryDao.updateRoot(id, newRootUri, displayName)
            return RelinkResult.Success
        }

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

        /** Raw comma-joined [com.jpishimwe.yatta.model.MetadataField] names — see
         * [com.jpishimwe.yatta.model.toLockedFields] for the parsed form (D3). */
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
            runCatching { getFetchedJson(seriesId) }
                .getOrNull()
                ?.let { json ->
                    runCatching { fetchedJsonCodec.decodeFromString<SeriesMetadata>(json) }
                        .getOrNull()
                }

        suspend fun upsertSeries(
            libraryId: Long,
            name: String,
            readingDirection: String?,
        ): Long {
            val nameKey =
                com.jpishimwe.yatta.data.metadata.TextNormalizer
                    .fold(name)
            return seriesDao.upsertSeries(libraryId, nameKey, name, readingDirection)
        }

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
        ): Long {
            val now = System.currentTimeMillis()
            return comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesId,
                    fileUri = fileUri,
                    comicHash = comicHash,
                    format = format,
                    pageCount = pageCount,
                    title = title,
                    seriesName = seriesName,
                    issueNumber = issueNumber,
                    contentSignature = contentSignature,
                    addedAt = now,
                    updatedAt = now,
                    numberKind = numberKind,
                    year = year,
                    edition = edition,
                ),
            )
        }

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
         * but files-then-column is the one that can't produce a dangling reference). Paired here
         * rather than left to two separate call sites so the wipe and the column reset can never
         * drift apart.
         */
        suspend fun clearCoverThumbnails() {
            coverThumbnailStore.clear()
            comicDao.clearAllCoverThumbPaths()
        }

        /** Marks [comicHash] fully read (last page, completed) — preserves any existing reading
         * mode/direction/fit, defaulting to Single/Ltr/Screen for a comic with no prior progress.
         * The `Ltr` fabricated for a comic with no prior progress is a placeholder for a non-null
         * column, never an authoritative choice — [directionPinned][ReadProgressEntity.directionPinned]
         * is carried forward (or left `false` for a fresh row) so this never masquerades as a user
         * pick. This is load-bearing, not cosmetic: [ReadProgressDao.upsert] is `REPLACE`-on-conflict,
         * so omitting the field here would silently reset a genuine user pin to `false` every time the
         * user marks a comic (or a whole series, via `markSeriesRead`) read. */
        suspend fun markComicRead(
            comicHash: String,
            pageCount: Int,
        ) {
            val existing = readProgressDao.getByHash(comicHash)
            readProgressDao.upsert(
                ReadProgressEntity(
                    comicHash = comicHash,
                    page = (pageCount - 1).coerceAtLeast(0),
                    readingMode = existing?.readingMode ?: ReadingMode.Single.name,
                    direction = existing?.direction ?: ReadingDirection.Ltr.name,
                    fitMode = existing?.fitMode ?: FitMode.Screen.name,
                    completed = true,
                    lastReadAt = System.currentTimeMillis(),
                    readingModePinned = existing?.readingModePinned ?: false,
                    directionPinned = existing?.directionPinned ?: false,
                ),
            )
        }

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

        /**
         * Renames [seriesId] to [canonicalName] (metadata write-back) and stores the match. If
         * [canonicalName]'s key collides with a **different** existing series row in the same
         * library, every comic moves to that row instead — the sharp edge called out in the
         * metadata-fetch plan's Approach §6: without this, a renamed series would duplicate rather
         * than converge on re-scan (the scan groups by `name_key`). The original row is left
         * orphaned with zero comics, same as any other empty series (hidden by `HAVING COUNT > 0`).
         * Returns the id comics now live under.
         */
        suspend fun reconcileSeriesMetadata(
            seriesId: Long,
            libraryId: Long,
            canonicalName: String,
            readingDirection: String?,
            mangadexId: String,
            metadataSource: String,
            summary: String?,
            status: String?,
            /** The serialized `SeriesMetadata` from this confirmed match (D4) — always overwritten,
             * unlike `locked_fields`: "what the last fetch returned" means the *last* one. */
            fetchedJson: String,
        ): Long {
            val nameKey =
                com.jpishimwe.yatta.data.metadata.TextNormalizer
                    .fold(canonicalName)
            val current = seriesDao.getById(seriesId) ?: return seriesId
            // Converge EVERY comic under this series on the canonical name — including entries the
            // user skipped in the match review. Their files weren't rewritten, so the next scan
            // reuses this stored name; without it they'd regroup under their old parsed name and
            // spawn a duplicate series row (the "series duplicates after writing" symptom).
            comicDao.updateSeriesNameForSeriesId(seriesId, canonicalName)
            val colliding = seriesDao.getByNameKey(libraryId, nameKey)
            return if (colliding != null && colliding.id != seriesId) {
                comicDao.reassignSeriesId(seriesId, colliding.id)
                seriesDao.update(
                    colliding.copy(
                        readingDirection = readingDirection ?: colliding.readingDirection,
                        mangadexId = mangadexId,
                        metadataSource = metadataSource,
                        summary = summary ?: colliding.summary,
                        status = status ?: colliding.status,
                        fetchedJson = fetchedJson,
                    ),
                )
                colliding.id
            } else {
                seriesDao.update(
                    current.copy(
                        name = canonicalName,
                        nameKey = nameKey,
                        readingDirection = readingDirection ?: current.readingDirection,
                        mangadexId = mangadexId,
                        metadataSource = metadataSource,
                        summary = summary,
                        status = status,
                        fetchedJson = fetchedJson,
                    ),
                )
                seriesId
            }
        }

        private fun SeriesWithStats.toDomain(): Series {
            val status =
                when {
                    comicCount == 0 -> ReadingStatus.Unread
                    completedCount >= comicCount && comicCount > 0 -> ReadingStatus.Read
                    startedCount > 0 -> ReadingStatus.InProgress
                    else -> ReadingStatus.Unread
                }
            return Series(
                id = seriesId,
                libraryId = libraryId,
                name = name,
                coverThumbPath = coverThumbPath,
                readingDirection =
                    readingDirection?.let {
                        runCatching { ReadingDirection.valueOf(it) }.getOrNull()
                    },
                comicCount = comicCount,
                readingStatus = status,
                summary = summary,
                status = this.status,
                matched = matched,
                completedCount = completedCount,
            )
        }

        private fun ComicEntity.toDomain(): Comic =
            Comic(
                id = id,
                seriesId = seriesId,
                fileUri = fileUri,
                comicHash = comicHash,
                format = format,
                pageCount = pageCount,
                coverThumbPath = coverThumbPath,
                title = title,
                seriesName = seriesName,
                issueNumber = issueNumber,
                addedAt = addedAt,
                numberKind =
                    numberKind?.let {
                        runCatching {
                            com.jpishimwe.yatta.model.NumberKind
                                .valueOf(it)
                        }.getOrNull()
                    },
                year = year,
                edition = edition,
                volume = volume,
                summary = summary,
                writer = writer,
                penciller = penciller,
                genre = genre,
                publisher = publisher,
                metadataYear = metadataYear,
                metadataReadingDirection =
                    metadataReadingDirection?.let {
                        runCatching { ReadingDirection.valueOf(it) }.getOrNull()
                    },
                metadataPendingWriteback = metadataPendingWriteback,
            )

        private fun ComicWithProgressData.toDomain(): ComicWithProgress {
            val comic =
                Comic(
                    id = comicId,
                    seriesId = seriesId,
                    fileUri = fileUri,
                    comicHash = comicHash,
                    format = format,
                    pageCount = pageCount,
                    coverThumbPath = coverThumbPath,
                    title = title,
                    seriesName = seriesName,
                    issueNumber = issueNumber,
                    addedAt = addedAt,
                    numberKind =
                        numberKind?.let {
                            runCatching {
                                com.jpishimwe.yatta.model.NumberKind
                                    .valueOf(it)
                            }.getOrNull()
                        },
                    year = year,
                    edition = edition,
                    volume = volume,
                    summary = summary,
                    writer = writer,
                    penciller = penciller,
                    genre = genre,
                    publisher = publisher,
                    metadataYear = metadataYear,
                    metadataReadingDirection =
                        metadataReadingDirection?.let {
                            runCatching { ReadingDirection.valueOf(it) }.getOrNull()
                        },
                    metadataPendingWriteback = metadataPendingWriteback,
                )
            val page = progressPage
            val mode = progressMode
            val dir = progressDir
            val fit = progressFit
            val progress =
                if (page != null && mode != null && dir != null && fit != null) {
                    ReadProgress(
                        comicHash = comicHash,
                        page = page,
                        readingMode =
                            runCatching { ReadingMode.valueOf(mode) }
                                .getOrDefault(ReadingMode.Single),
                        direction =
                            runCatching { ReadingDirection.valueOf(dir) }
                                .getOrDefault(ReadingDirection.Ltr),
                        fitMode =
                            runCatching { FitMode.valueOf(fit) }
                                .getOrDefault(FitMode.Screen),
                        completed = progressCompleted ?: false,
                        lastReadAt = progressLastReadAt ?: 0L,
                    )
                } else {
                    null
                }
            return ComicWithProgress(comic, progress)
        }
    }
