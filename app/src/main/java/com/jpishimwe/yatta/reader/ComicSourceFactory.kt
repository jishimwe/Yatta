package com.jpishimwe.yatta.reader

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.reader.source.ContentResolverFolderProvider
import com.jpishimwe.yatta.reader.source.FolderComicSource
import com.jpishimwe.yatta.reader.source.SeekableChannelOpener
import com.jpishimwe.yatta.reader.source.ZipComicSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.nio.channels.SeekableByteChannel
import javax.inject.Inject
import javax.inject.Singleton

/** A picked comic was a recognised format the engine can't read yet (e.g. PDF before Phase 1b). */
class UnsupportedComicFormatException(
    message: String,
) : Exception(message)

/**
 * Picks and assembles the right [ComicSource] for a [ComicInput], wiring the Android-coupled seams
 * (SAF PFD channel for archives, `ContentResolver` enumeration for folders). The reader never sees
 * which format it got. Opening runs off the main thread (reads the ZIP central directory).
 */
@Singleton
class ComicSourceFactory
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val cache: PageExtractionCache,
        private val sourceFactory: SubSamplingSourceFactory,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) {
        suspend fun open(input: ComicInput): ComicSource =
            withContext(ioDispatcher) {
                val comicId = comicIdFor(input.uri)
                val title = displayName(input.uri)
                when (input) {
                    is ComicInput.Folder ->
                        FolderComicSource(
                            comicId = comicId,
                            provider = ContentResolverFolderProvider(context, input.uri),
                            cache = cache,
                            sourceFactory = sourceFactory,
                            ioDispatcher = ioDispatcher,
                            title = title,
                        )

                    is ComicInput.Archive -> openArchive(input.uri, comicId, title)
                }
            }

        private fun openArchive(
            uri: Uri,
            comicId: String,
            title: String?,
        ): ComicSource =
            when (detectArchiveFormat(uri, title)) {
                ArchiveFormat.Zip ->
                    ZipComicSource(
                        comicId = comicId,
                        channelOpener = pfdChannelOpener(uri),
                        cache = cache,
                        sourceFactory = sourceFactory,
                        ioDispatcher = ioDispatcher,
                        title = title,
                    )

                ArchiveFormat.Pdf ->
                    throw UnsupportedComicFormatException("PDF support arrives in Phase 1b")

                ArchiveFormat.Rar ->
                    throw UnsupportedComicFormatException("CBR/RAR support arrives in Phase 5")

                ArchiveFormat.SevenZip ->
                    throw UnsupportedComicFormatException("CB7/7z support arrives in Phase 5")
            }

        private fun pfdChannelOpener(uri: Uri): SeekableChannelOpener =
            SeekableChannelOpener {
                val pfd =
                    context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw FileNotFoundException(uri.toString())
                // Closing the channel closes the stream, which closes the PFD (and its fd).
                ParcelFileDescriptor.AutoCloseInputStream(pfd).channel as SeekableByteChannel
            }

        private fun detectArchiveFormat(
            uri: Uri,
            title: String?,
        ): ArchiveFormat {
            // Trust the bytes first; the extension is frequently wrong (e.g. a RAR named .cbz).
            archiveFormatFromMagic(readMagic(uri))?.let { return it }
            // Header unreadable/unrecognised: fall back to extension + MIME.
            val mime = context.contentResolver.getType(uri)
            val ext = title?.substringAfterLast('.', "")?.lowercase()
            return when {
                ext == "pdf" || mime == "application/pdf" -> ArchiveFormat.Pdf
                else -> ArchiveFormat.Zip // .cbz/.zip and anything else we try as a ZIP
            }
        }

        private fun readMagic(uri: Uri): ByteArray? =
            runCatching {
                val stream = context.contentResolver.openInputStream(uri) ?: return@runCatching null
                stream.use { it.readNBytes(MAGIC_BYTE_COUNT) }
            }.getOrNull()

        private fun displayName(uri: Uri): String? =
            runCatching {
                context.contentResolver
                    .query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst() &&
                            cursor.columnCount > 0
                        ) {
                            cursor.getString(0)
                        } else {
                            null
                        }
                    }
            }.getOrNull()

        private companion object {
            /** Enough leading bytes to recognise ZIP / RAR / 7z / PDF signatures. */
            const val MAGIC_BYTE_COUNT = 8
        }
    }
