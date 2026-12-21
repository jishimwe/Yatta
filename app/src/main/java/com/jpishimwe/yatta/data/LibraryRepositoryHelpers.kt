package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.ComicEntity
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.LibraryEntity
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.ReadProgressEntity
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.metadata.TextNormalizer
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.RelinkResult
import com.jpishimwe.yatta.model.SeriesMetadata
import kotlinx.serialization.json.Json

/**
 * `series.fetched_json` is a blob this app wrote, possibly at a different version than the one
 * reading it — [Json.ignoreUnknownKeys] so a column written by a newer build (one more metadata
 * field) degrades to the fields this build knows, instead of failing the whole decode and silently
 * showing an unmatched series. Matches `NetworkModule`'s own configuration.
 */
private val fetchedJsonCodec = Json { ignoreUnknownKeys = true }

internal fun decodeFetchedSeriesMetadata(fetchedJson: String?): SeriesMetadata? =
    fetchedJson?.let { json ->
        runCatching { fetchedJsonCodec.decodeFromString<SeriesMetadata>(json) }.getOrNull()
    }

internal suspend fun LibraryDao.addLibraryRootIdempotent(
    rootUri: String,
    displayName: String,
): Long {
    // Multi-root: adding a folder appends a root, still idempotent on the same URI.
    val existing = getByUri(rootUri)
    if (existing != null) return existing.id
    return insert(
        LibraryEntity(
            rootUri = rootUri,
            displayName = displayName,
            addedAt = System.currentTimeMillis(),
        ),
    )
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
internal suspend fun LibraryDao.relinkLibraryRoot(
    id: Long,
    newRootUri: String,
    displayName: String,
): RelinkResult {
    val target = getById(id) ?: return RelinkResult.NotFound
    if (target.rootUri == newRootUri) {
        // Same folder re-picked: the row needs nothing, the grant is what changed.
        return RelinkResult.Success
    }
    // `libraries.root_uri` is uniquely indexed, so re-pointing one root at another's folder
    // would throw. Report it instead — silently merging two roots is not this action's job.
    val clash = getByUri(newRootUri)
    if (clash != null) return RelinkResult.AlreadyLinked(clash.displayName)
    updateRoot(id, newRootUri, displayName)
    return RelinkResult.Success
}

internal suspend fun ComicDao.upsertComicRow(
    seriesId: Long,
    fileUri: String,
    comicHash: String,
    format: String,
    pageCount: Int,
    title: String?,
    seriesName: String?,
    issueNumber: Float?,
    contentSignature: Long,
    numberKind: String?,
    year: Int?,
    edition: String?,
): Long {
    val now = System.currentTimeMillis()
    return upsertComic(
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

/**
 * Marks [comicHash] fully read (last page, completed) — preserves any existing reading
 * mode/direction/fit, defaulting to Single/Ltr/Screen for a comic with no prior progress.
 * The `Ltr` fabricated for a comic with no prior progress is a placeholder for a non-null
 * column, never an authoritative choice — [directionPinned][ReadProgressEntity.directionPinned]
 * is carried forward (or left `false` for a fresh row) so this never masquerades as a user
 * pick. This is load-bearing, not cosmetic: [ReadProgressDao.upsert] is `REPLACE`-on-conflict,
 * so omitting the field here would silently reset a genuine user pin to `false` every time the
 * user marks a comic (or a whole series, via `markSeriesRead`) read.
 */
internal suspend fun ReadProgressDao.markComicCompleted(
    comicHash: String,
    pageCount: Int,
) {
    val existing = getByHash(comicHash)
    upsert(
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

/**
 * Renames [seriesId] to [canonicalName] (metadata write-back) and stores the match. If
 * [canonicalName]'s key collides with a **different** existing series row in the same
 * library, every comic moves to that row instead — the sharp edge called out in the
 * metadata-fetch plan's Approach §6: without this, a renamed series would duplicate rather
 * than converge on re-scan (the scan groups by `name_key`). The original row is left
 * orphaned with zero comics, same as any other empty series (hidden by `HAVING COUNT > 0`).
 * Returns the id comics now live under.
 */
internal suspend fun reconcileSeriesMetadataInDb(
    seriesDao: SeriesDao,
    comicDao: ComicDao,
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
    val nameKey = TextNormalizer.fold(canonicalName)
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
