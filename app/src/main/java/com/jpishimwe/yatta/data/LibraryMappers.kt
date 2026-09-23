package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicEntity
import com.jpishimwe.yatta.data.local.ComicWithProgressData
import com.jpishimwe.yatta.data.local.SeriesWithStats
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series

/** Entity → domain mappers for [LibraryRepository], split out to keep the repository itself under
 *  the file-size cap. Internal, not private: [LibraryRepository] is their only caller. */
internal fun SeriesWithStats.toDomain(): Series {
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

internal fun ComicEntity.toDomain(): Comic =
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

internal fun ComicWithProgressData.toDomain(): ComicWithProgress {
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
