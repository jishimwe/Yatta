package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.github.junrar.Archive
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.reader.ArchiveFormat
import com.jpishimwe.yatta.reader.archiveFormatFromMagic
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.source.ChannelVolumeManager
import com.jpishimwe.yatta.reader.source.SeekableChannelOpener
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarFile
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.nio.channels.SeekableByteChannel

private const val TAG = "ConvertComicWorker"

/**
 * Converts a RAR4 / CB7 / CBT comic to CBZ in-place over its SAF document URI.
 *
 * **What it does:**
 * 1. Reads magic bytes to detect the actual format (skips if already ZIP).
 * 2. Opens the raw archive library directly (never through [com.jpishimwe.yatta.reader.ComicSource],
 *    which would lose original entry names and ComicInfo.xml).
 * 3. Copies **every entry byte-for-byte** — images *and* ComicInfo.xml and any sidecars —
 *    into a [ZipArchiveOutputStream] written to a temp file in app cache (no re-encode).
 * 4. On success, overwrites the original document in-place via `openOutputStream(uri, "wt")`.
 *    This is **not atomic**: a crash during step 4 can corrupt the original. The URI (and thus
 *    the comicHash) is preserved, so user progress and bookmarks survive.
 * 5. Enqueues a [LibraryScanWorker] for the first library to refresh metadata.
 *
 * **Not supported:** RAR5 (cannot be read in-app — user must convert externally).
 *
 * Enqueue via [buildRequest] / [enqueueUnique] with the comic's SAF URI string.
 */
@HiltWorker
class ConvertComicWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val libraryRepository: LibraryRepository,
        private val workManager: WorkManager,
        private val pageExtractionCache: PageExtractionCache,
        private val pageThumbnailStore: PageThumbnailStore,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : CoroutineWorker(context, params) {
        companion object {
            const val KEY_COMIC_URI = "comic_uri"
            const val KEY_ERROR = "error"
            const val KEY_PROGRESS = "progress"

            fun buildRequest(comicUri: String): OneTimeWorkRequest =
                OneTimeWorkRequestBuilder<ConvertComicWorker>()
                    .setInputData(workDataOf(KEY_COMIC_URI to comicUri))
                    .build()

            fun enqueueUnique(
                workManager: WorkManager,
                comicUri: String,
            ) {
                workManager.enqueueUniqueWork(
                    "convert_$comicUri",
                    ExistingWorkPolicy.KEEP,
                    buildRequest(comicUri),
                )
            }
        }

        override suspend fun doWork(): Result =
            withContext(ioDispatcher) {
                val uriStr =
                    inputData.getString(KEY_COMIC_URI)
                        ?: return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(R.string.error_missing_comic_uri),
                            ),
                        )
                val uri = Uri.parse(uriStr)

                // Detect real format via magic bytes (not the stored format string)
                val magic =
                    runCatching {
                        applicationContext.contentResolver.openInputStream(uri)?.use {
                            it.readNBytes(8)
                        }
                    }.getOrNull()
                        ?: return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(
                                        R.string.error_cannot_read_archive,
                                    ),
                            ),
                        )

                when (archiveFormatFromMagic(magic)) {
                    ArchiveFormat.Zip -> {
                        Log.d(TAG, "Already ZIP — skipping convert for $uriStr")
                        return@withContext Result.success()
                    }
                    ArchiveFormat.Rar5 ->
                        return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(R.string.reader_error_rar5),
                            ),
                        )
                    ArchiveFormat.Pdf ->
                        return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(R.string.error_pdf_unsupported),
                            ),
                        )
                    else -> Unit
                }

                setProgress(workDataOf(KEY_PROGRESS to 10))

                val tempFile =
                    File(
                        applicationContext.cacheDir,
                        "convert_${System.currentTimeMillis()}.cbz.tmp",
                    )

                val convertOk =
                    runCatching {
                        when (archiveFormatFromMagic(magic)) {
                            ArchiveFormat.Rar -> convertRar(uri, tempFile)
                            ArchiveFormat.SevenZip -> convertSevenZip(uri, tempFile)
                            else -> convertTar(uri, tempFile)
                        }
                    }.onFailure { e ->
                        Log.e(TAG, "Conversion failed for $uriStr", e)
                        tempFile.delete()
                    }.getOrDefault(false)

                if (!convertOk) {
                    return@withContext Result.failure(
                        workDataOf(
                            KEY_ERROR to
                                applicationContext.getString(R.string.error_conversion_failed),
                        ),
                    )
                }

                setProgress(workDataOf(KEY_PROGRESS to 80))

                // Write-back in-place: preserves URI/hash so user data survives.
                val writeOk =
                    ArchiveWriteBack.replaceInPlace(
                        applicationContext.contentResolver,
                        uri,
                        tempFile,
                    )

                tempFile.delete()

                if (!writeOk) {
                    return@withContext Result.failure(
                        workDataOf(
                            KEY_ERROR to
                                applicationContext.getString(R.string.error_write_back_failed),
                        ),
                    )
                }

                // `replaceInPlace` above rewrote the archive under this comic's unchanged URI/hash
                // (that's the whole point — user progress and bookmarks survive), so every extracted
                // page and thumbnail cached under that hash is now stale. Evict both directly rather
                // than relying on the rescan enqueued below, which silently no-ops when the library
                // lookup fails.
                val comic = runCatching { libraryRepository.getComicByUri(uriStr) }.getOrNull()
                if (comic != null) {
                    pageExtractionCache.evictComic(comic.comicHash)
                    pageThumbnailStore.evictComic(comic.comicHash)
                }

                setProgress(workDataOf(KEY_PROGRESS to 90))

                // Trigger re-scan so the *converted comic's own* root picks up the updated file —
                // not necessarily the first-added root, now that a second one can exist.
                val library =
                    runCatching {
                        comic?.let { libraryRepository.getLibraryForSeries(it.seriesId) }
                    }.getOrNull()
                if (library != null) {
                    workManager.enqueue(
                        OneTimeWorkRequestBuilder<LibraryScanWorker>()
                            .setInputData(
                                workDataOf(
                                    LibraryScanWorker.KEY_LIBRARY_ID to library.id,
                                    LibraryScanWorker.KEY_ROOT_URI to library.rootUri,
                                ),
                            ).build(),
                    )
                }

                setProgress(workDataOf(KEY_PROGRESS to 100))
                Result.success()
            }

        private fun convertRar(
            uri: Uri,
            tempFile: File,
        ): Boolean {
            val pfd =
                applicationContext.contentResolver.openFileDescriptor(uri, "r")
                    ?: return false
            pfd.use {
                // Read RAR via a seekable channel (ChannelVolumeManager) rather than Archive(stream),
                // which would buffer the entire archive into RAM and OOM on large CBRs.
                val opener =
                    SeekableChannelOpener {
                        ParcelFileDescriptor
                            .AutoCloseInputStream(
                                pfd,
                            ).channel as SeekableByteChannel
                    }
                Archive(ChannelVolumeManager(opener), null, null).use { archive ->
                    ZipArchiveOutputStream(tempFile.outputStream()).use { zipOut ->
                        for (header in archive.fileHeaders) {
                            val name = header.fileName ?: continue
                            zipOut.putArchiveEntry(ZipArchiveEntry(name))
                            archive.getInputStream(header).use { it.copyTo(zipOut) }
                            zipOut.closeArchiveEntry()
                        }
                    }
                }
            }
            return true
        }

        private fun convertSevenZip(
            uri: Uri,
            tempFile: File,
        ): Boolean {
            val pfd =
                applicationContext.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw FileNotFoundException(uri.toString())
            pfd.use {
                val channel =
                    ParcelFileDescriptor
                        .AutoCloseInputStream(
                            pfd,
                        ).channel as SeekableByteChannel
                SevenZFile.builder().setSeekableByteChannel(channel).get().use { sevenZ ->
                    ZipArchiveOutputStream(tempFile.outputStream()).use { zipOut ->
                        for (entry in sevenZ.entries) {
                            if (entry.isDirectory) continue
                            val name = entry.name ?: continue
                            zipOut.putArchiveEntry(ZipArchiveEntry(name))
                            sevenZ.getInputStream(entry).use { it.copyTo(zipOut) }
                            zipOut.closeArchiveEntry()
                        }
                    }
                }
            }
            return true
        }

        private fun convertTar(
            uri: Uri,
            tempFile: File,
        ): Boolean {
            val pfd =
                applicationContext.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw FileNotFoundException(uri.toString())
            pfd.use {
                val channel =
                    ParcelFileDescriptor
                        .AutoCloseInputStream(
                            pfd,
                        ).channel as SeekableByteChannel
                TarFile(channel).use { tar ->
                    ZipArchiveOutputStream(tempFile.outputStream()).use { zipOut ->
                        for (entry in tar.entries) {
                            if (entry.isDirectory) continue
                            zipOut.putArchiveEntry(ZipArchiveEntry(entry.name))
                            tar.getInputStream(entry).use { it.copyTo(zipOut) }
                            zipOut.closeArchiveEntry()
                        }
                    }
                }
            }
            return true
        }
    }
