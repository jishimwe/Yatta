package com.jpishimwe.yatta.data.metadata.write

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.jpishimwe.yatta.data.scan.ArchiveWriteBack
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.reader.ArchiveFormat
import com.jpishimwe.yatta.reader.archiveFormatFromMagic
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import java.io.File
import java.nio.channels.SeekableByteChannel
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "CbzMetadataWriter"
private const val COMIC_INFO_NAME = "ComicInfo.xml"
private const val FORMAT_CBZ = "CBZ"

/** Enough leading bytes to confirm the ZIP "PK" signature — mirrors `ComicSourceFactory`. */
private const val MAGIC_BYTE_COUNT = 8

/**
 * Rewrites a CBZ's `ComicInfo.xml` losslessly: every other entry is copied byte-for-byte via
 * [ZipFile.copyRawEntries] (no recompression — a hard rule for page-image fidelity), the new
 * `ComicInfo.xml` is appended as a fresh DEFLATED entry, the result is validated, then swapped in
 * over the original via the shared [ArchiveWriteBack] temp-then-replace scaffold (never edited
 * in place — a crash mid-rewrite leaves the original untouched).
 */
@Singleton
class CbzMetadataWriter
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : MetadataWriter {
        override suspend fun writeMetadata(
            uri: Uri,
            format: String,
            metadata: ComicMetadata,
        ): MetadataWriteResult =
            withContext(ioDispatcher) {
                if (format !=
                    FORMAT_CBZ
                ) {
                    return@withContext MetadataWriteResult.UnsupportedFormat(format)
                }

                // Belt-and-suspenders: `format` came from Room and may be stale/wrong (e.g. a RAR/7z
                // scanlation repack mislabelled `.cbz`, stored as "CBZ" before scan-time magic
                // detection existed). Confirm the bytes are really ZIP before opening a `ZipFile` —
                // Commons Compress throws a raw `ZipException` on a non-ZIP, which would otherwise
                // crash this worker instead of surfacing a clean unsupported result.
                val header =
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use {
                            it.readNBytes(MAGIC_BYTE_COUNT)
                        }
                    }.getOrNull()
                if (archiveFormatFromMagic(header) != ArchiveFormat.Zip) {
                    return@withContext MetadataWriteResult.UnsupportedFormat(format)
                }

                val tempFile =
                    File(context.cacheDir, "metadata_${System.currentTimeMillis()}.cbz.tmp")
                val comicInfoBytes = ComicInfoWriter.write(metadata)

                val rewriteOk =
                    runCatching { rewrite(uri, tempFile, comicInfoBytes) }
                        .onFailure { e -> Log.e(TAG, "Rewrite failed for $uri", e) }
                        .getOrDefault(false)

                if (!rewriteOk) {
                    tempFile.delete()
                    return@withContext MetadataWriteResult.Failed("Couldn't rewrite archive")
                }

                val writeOk =
                    ArchiveWriteBack.replaceInPlace(
                        context.contentResolver,
                        uri,
                        tempFile,
                    )
                tempFile.delete()

                if (!writeOk) {
                    MetadataWriteResult.Failed("Write-back to storage failed")
                } else {
                    MetadataWriteResult.Success
                }
            }

        /** Returns true only if the temp archive was built AND validated (see class doc). */
        private fun rewrite(
            uri: Uri,
            tempFile: File,
            comicInfoBytes: ByteArray,
        ): Boolean {
            var originalEntryCount = 0
            val pfd =
                context.contentResolver.openFileDescriptor(uri, "r") ?: return false
            pfd.use {
                val channel =
                    ParcelFileDescriptor.AutoCloseInputStream(pfd).channel as SeekableByteChannel
                ZipFile.builder().setSeekableByteChannel(channel).get().use { zip ->
                    originalEntryCount =
                        Collections.list(zip.entries).count { !isComicInfo(it.name) }
                    ZipArchiveOutputStream(tempFile.outputStream()).use { zipOut ->
                        zip.copyRawEntries(zipOut) { entry -> !isComicInfo(entry.name) }
                        zipOut.putArchiveEntry(ZipArchiveEntry(COMIC_INFO_NAME))
                        zipOut.write(comicInfoBytes)
                        zipOut.closeArchiveEntry()
                    }
                }
            }

            val newEntryCount =
                ZipFile.builder().setFile(tempFile).get().use { verify ->
                    Collections.list(verify.entries).size
                }
            return newEntryCount == originalEntryCount + 1
        }

        private fun isComicInfo(name: String): Boolean =
            name.substringAfterLast('/').equals(COMIC_INFO_NAME, ignoreCase = true)
    }
