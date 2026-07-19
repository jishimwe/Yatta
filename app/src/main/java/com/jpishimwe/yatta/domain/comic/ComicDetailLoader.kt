package com.jpishimwe.yatta.domain.comic

import android.content.Context
import android.net.Uri
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.toLockedFields
import com.jpishimwe.yatta.reader.ArchiveFormat
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.archiveFormatFromMagic
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Composes a comic's detail from the two very different cost tiers `ComicSheetViewModel.loadDetails`
 * used to assemble privately (match-review-diff plan) — the Room tier ([observe]) and the file-IO
 * tier ([loadFile]), behind separate entry points so a caller has to *ask* for an archive open rather
 * than receiving one by default. That boundary is what stops a review grid from accidentally opening
 * one archive per row, which a comment saying "don't do this in a list" would not.
 */
@Singleton
class ComicDetailLoader
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
        private val comicSourceFactory: ComicSourceFactory,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        /**
         * The Room tier. [ComicDetail.cwp] tracks every emission (a mark-read tap reflects
         * immediately); [ComicDetail.seriesName]/[ComicDetail.lockedFields]/[ComicDetail.fetchedValues]
         * re-derive on every emission too — cheap, Room-only reads. A caller that must not let a later
         * `cwp`-only change clobber in-progress state (edit mode) takes only [ComicDetail.cwp] from a
         * second emission and keeps its own copy of the rest, exactly as `ComicSheetViewModel` does.
         */
        fun observe(comicId: Long): Flow<ComicDetail?> =
            libraryRepository.getComicWithProgressById(comicId).map { cwp ->
                cwp?.let { buildDetail(it) }
            }

        private suspend fun buildDetail(cwp: ComicWithProgress): ComicDetail {
            val seriesName =
                runCatching {
                    libraryRepository.getSeriesById(cwp.comic.seriesId).first()?.name
                }.getOrNull() ?: cwp.comic.seriesName
            val lockedFields =
                runCatching { libraryRepository.getLockedFields(cwp.comic.id) }
                    .getOrNull()
                    .orEmpty()
                    .toLockedFields()
            val fetchedSeries =
                runCatching { libraryRepository.getFetchedJson(cwp.comic.seriesId) }
                    .getOrNull()
                    ?.let { json ->
                        runCatching {
                            Json.decodeFromString(SeriesMetadata.serializer(), json)
                        }.getOrNull()
                    }
            return ComicDetail(
                cwp = cwp,
                seriesName = seriesName,
                lockedFields = lockedFields,
                fetchedValues = fetchedFieldValues(fetchedSeries),
            )
        }

        /** The file-IO tier — opens the archive to read `ComicInfo.xml` and check convertibility by
         * magic bytes. Explicit opt-in call, never bundled into [observe]'s emissions. */
        suspend fun loadFile(comic: Comic): ComicFileDetail {
            val metadata =
                runCatching {
                    withContext(ioDispatcher) {
                        val source = comicSourceFactory.open(comic.toComicInput())
                        val result = source.metadata()
                        source.close()
                        result
                    }
                }.getOrNull()
            val isConvertible = withContext(ioDispatcher) { isConvertibleByMagic(comic) }
            return ComicFileDetail(metadata = metadata, isConvertible = isConvertible)
        }

        private fun Comic.toComicInput(): ComicInput {
            val uri = Uri.parse(fileUri)
            return if (format == FORMAT_FOLDER) ComicInput.Folder(uri) else ComicInput.Archive(uri)
        }

        private fun isConvertibleByMagic(comic: Comic): Boolean {
            if (comic.format !in CONVERTIBLE_FORMATS) return false
            // TAR has no reliable magic bytes — archiveFormatFromMagic never returns Tar. Trust the
            // DB format field instead, mirroring SeriesDetailViewModel.
            if (comic.format == "CBT") return true
            val uri = Uri.parse(comic.fileUri)
            val magic =
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readNBytes(8) }
                }.getOrNull() ?: return false
            return when (archiveFormatFromMagic(magic)) {
                ArchiveFormat.Rar, ArchiveFormat.SevenZip -> true
                else -> false
            }
        }

        private companion object {
            const val FORMAT_FOLDER = "FOLDER"
            val CONVERTIBLE_FORMATS = setOf("CBR", "CB7", "CBT")
        }
    }
