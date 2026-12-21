package com.jpishimwe.yatta.ui.comic

import android.content.Context
import android.net.Uri
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.scan.SafPermissions
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.serializeLockedFields

/**
 * File-vs-Room merge for one field (#61). Normally the freshly parsed file value wins and
 * Room only fills a gap — respects an edit made outside Yatta. When [roomFirst] (this
 * comic's last save had its archive write withheld), Room is authoritative **outright**,
 * `null` included — `updateFullMetadata`'s pending write always captures the complete form,
 * so a `null` there means the user genuinely cleared the field, not "nothing known." Falling
 * back to `fileValue` in that case would silently restore the stale, never-touched value.
 */
private fun <T> resolve(
    fileValue: T?,
    roomValue: T?,
    roomFirst: Boolean,
): T? = if (roomFirst) roomValue else fileValue ?: roomValue

internal fun buildComicMetadataForm(
    comic: Comic,
    existing: ComicMetadata?,
    seriesName: String?,
): ComicMetadataForm {
    val roomFirst = comic.metadataPendingWriteback
    // `series` keeps its extra middle tier (the `series` table's own canonical name) between
    // the file value and the Room fallback — on whichever side `roomFirst` puts `comic.seriesName`.
    val series =
        if (roomFirst) {
            comic.seriesName?.takeIf { it.isNotBlank() } ?: existing?.series
                ?: seriesName.orEmpty()
        } else {
            existing?.series ?: seriesName ?: comic.seriesName.orEmpty()
        }
    return ComicMetadataForm(
        title = resolve(existing?.title, comic.title, roomFirst).orEmpty(),
        series = series,
        issueNumber =
            resolve(
                existing?.issueNumber,
                comic.issueNumber,
                roomFirst,
            )?.toString().orEmpty(),
        volume = resolve(existing?.volume, comic.volume, roomFirst)?.toString().orEmpty(),
        summary = resolve(existing?.summary, comic.summary, roomFirst).orEmpty(),
        writer = resolve(existing?.writer, comic.writer, roomFirst).orEmpty(),
        penciller = resolve(existing?.penciller, comic.penciller, roomFirst).orEmpty(),
        genre = resolve(existing?.genre, comic.genre, roomFirst).orEmpty(),
        publisher = resolve(existing?.publisher, comic.publisher, roomFirst).orEmpty(),
        // Room-side fallback is `metadataYear`, not `year` — `year` is `ComicNameParser`-derived
        // from the filename (hero numeral, VolumeMatcher) and means something else entirely.
        year = resolve(existing?.year, comic.metadataYear, roomFirst)?.toString().orEmpty(),
        readingDirection =
            resolve(existing?.readingDirection, comic.metadataReadingDirection, roomFirst),
    )
}

internal fun ComicMetadataForm.withUpdatedField(
    field: MetadataField,
    value: String,
): ComicMetadataForm =
    when (field) {
        MetadataField.Title -> copy(title = value)
        MetadataField.Series -> copy(series = value)
        MetadataField.IssueNumber -> copy(issueNumber = value)
        MetadataField.Volume -> copy(volume = value)
        MetadataField.Summary -> copy(summary = value)
        MetadataField.Writer -> copy(writer = value)
        MetadataField.Penciller -> copy(penciller = value)
        MetadataField.Genre -> copy(genre = value)
        MetadataField.Publisher -> copy(publisher = value)
        MetadataField.Year -> copy(year = value)
    }

internal fun ComicMetadataForm.toComicMetadata(loadedMetadata: ComicMetadata?): ComicMetadata =
    ComicMetadata(
        pageCount = 0,
        title = title.ifBlank { null },
        series = series.ifBlank { null },
        issueNumber = issueNumber.toFloatOrNull(),
        volume = volume.toIntOrNull(),
        summary = summary.ifBlank { null },
        writer = writer.ifBlank { null },
        penciller = penciller.ifBlank { null },
        genre = genre.ifBlank { null },
        publisher = publisher.ifBlank { null },
        year = year.toIntOrNull(),
        readingDirection = readingDirection,
        // Not on this form, so not the user's to clear by saving something else.
        count = loadedMetadata?.count,
        web = loadedMetadata?.web,
        ageRating = loadedMetadata?.ageRating,
        languageIso = loadedMetadata?.languageIso,
    )

internal fun ComicSheetUiState.Loaded.enteringEdit(): ComicSheetUiState.Loaded =
    copy(
        mode = ComicSheetMode.Edit,
        formSnapshot = form,
        lockedFieldsSnapshot = lockedFields,
        error = null,
    )

internal fun ComicSheetUiState.Loaded.cancellingEdit(): ComicSheetUiState.Loaded =
    copy(
        mode = ComicSheetMode.View,
        form = formSnapshot ?: form,
        lockedFields = lockedFieldsSnapshot ?: lockedFields,
        formSnapshot = null,
        lockedFieldsSnapshot = null,
        error = null,
    )

internal fun ComicSheetUiState.Loaded.togglingLock(field: MetadataField): ComicSheetUiState.Loaded =
    copy(
        lockedFields = if (field in lockedFields) lockedFields - field else lockedFields + field,
    )

/**
 * Fail fast on a legacy read-only library grant with an actionable message, rather than a generic
 * "storage failed" the user can only retry into.
 */
internal suspend fun hasSeriesLibraryWritePermission(
    context: Context,
    libraryRepository: LibraryRepository,
    seriesId: Long,
): Boolean {
    val library =
        runCatching { libraryRepository.getLibraryForSeries(seriesId) }.getOrNull()
            ?: return true
    return SafPermissions.hasWritePermission(
        context.contentResolver,
        Uri.parse(library.rootUri),
    )
}

/**
 * Shared persistence tail of a successful (or withheld-by-preference) save — persists every form
 * field to Room (#61), not just the two `ComicDao.updateAfterMetadataWriteBack` can carry, plus
 * locked fields and a deduped library rescan.
 */
internal suspend fun persistEditedComicMetadata(
    libraryRepository: LibraryRepository,
    scanRepository: ScanRepository,
    comic: Comic,
    form: ComicMetadataForm,
    lockedFields: Set<MetadataField>,
    pendingWriteback: Boolean,
) {
    libraryRepository.updateComicFullMetadata(
        comicId = comic.id,
        title = form.title.ifBlank { null },
        seriesName = form.series.ifBlank { comic.seriesName ?: "" },
        issueNumber = form.issueNumber.toFloatOrNull(),
        volume = form.volume.toIntOrNull(),
        summary = form.summary.ifBlank { null },
        writer = form.writer.ifBlank { null },
        penciller = form.penciller.ifBlank { null },
        genre = form.genre.ifBlank { null },
        publisher = form.publisher.ifBlank { null },
        metadataYear = form.year.toIntOrNull(),
        readingDirection = form.readingDirection?.name,
        pendingWriteback = pendingWriteback,
    )
    libraryRepository.setLockedFields(
        comic.id,
        lockedFields.serializeLockedFields(),
    )
    val library =
        runCatching { libraryRepository.getLibraryForSeries(comic.seriesId) }.getOrNull()
            ?: return
    // Reuse the single unique "library_scan" work (deduped + visible) rather than stacking
    // an invisible parallel full-library scan on every save.
    scanRepository.startScan(library.id, library.rootUri)
}
