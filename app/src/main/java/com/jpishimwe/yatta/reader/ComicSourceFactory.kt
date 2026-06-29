package com.jpishimwe.yatta.reader

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.reader.decode.MemoryBudget
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.reader.source.AndroidPdfDocumentRenderer
import com.jpishimwe.yatta.reader.source.ContentResolverFolderProvider
import com.jpishimwe.yatta.reader.source.FolderComicSource
import com.jpishimwe.yatta.reader.source.PdfComicSource
import com.jpishimwe.yatta.reader.source.RarComicSource
import com.jpishimwe.yatta.reader.source.SeekableChannelOpener
import com.jpishimwe.yatta.reader.source.SevenZipComicSource
import com.jpishimwe.yatta.reader.source.TarComicSource
import com.jpishimwe.yatta.reader.source.ZipComicSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.nio.channels.SeekableByteChannel
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A picked comic was a recognised format the engine can't read in-app.
 * [isRar5] is true when the file is a RAR5 archive — the reader shows a distinct
 * "convert externally" message and does not offer the in-app convert action.
 */
class UnsupportedComicFormatException(
    message: String,
    val isRar5: Boolean = false,
) : Exception(message)

/**
 * Picks and assembles the right [ComicSource] for a [ComicInput], wiring the Android-coupled seams
 * (SAF PFD channel for archives and PDFs, `ContentResolver` enumeration for folders). The reader
 * never sees which format it got. Opening runs off the main thread.
 */
@Singleton
class ComicSourceFactory
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val cache: PageExtractionCache,
        private val sourceFactory: SubSamplingSourceFactory,
        private val budget: MemoryBudget,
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

                ArchiveFormat.Rar ->
                    RarComicSource(
                        comicId = comicId,
                        channelOpener = pfdChannelOpener(uri),
                        cache = cache,
                        sourceFactory = sourceFactory,
                        ioDispatcher = ioDispatcher,
                        title = title,
                    )

                ArchiveFormat.Rar5 ->
                    throw UnsupportedComicFormatException(
                        "RAR5 is not supported — convert externally (e.g. with 7-Zip or WinRAR), then re-scan",
                        isRar5 = true,
                    )

                ArchiveFormat.SevenZip ->
                    SevenZipComicSource(
                        comicId = comicId,
                        channelOpener = pfdChannelOpener(uri),
                        cache = cache,
                        sourceFactory = sourceFactory,
                        ioDispatcher = ioDispatcher,
                        title = title,
                    )

                ArchiveFormat.Tar ->
                    TarComicSource(
                        comicId = comicId,
                        channelOpener = pfdChannelOpener(uri),
                        cache = cache,
                        sourceFactory = sourceFactory,
                        ioDispatcher = ioDispatcher,
                        title = title,
                    )

                ArchiveFormat.Pdf -> {
                    val pfd =
                        context.contentResolver.openFileDescriptor(uri, "r")
                            ?: throw FileNotFoundException(uri.toString())
                    PdfComicSource(
                        comicId = comicId,
                        renderer = AndroidPdfDocumentRenderer(pfd),
                        cache = cache,
                        sourceFactory = sourceFactory,
                        budget = budget,
                        ioDispatcher = ioDispatcher,
                        title = title,
                    )
                }
            }

        private fun pfdChannelOpener(uri: Uri): SeekableChannelOpener =
            SeekableChannelOpener {
                val pfd =
                    context.contentResolver.openFileDescriptor(uri, "r")
                        ?: throw FileNotFoundException(uri.toString())
                ParcelFileDescriptor.AutoCloseInputStream(pfd).channel as SeekableByteChannel
            }

        private fun detectArchiveFormat(
            uri: Uri,
            title: String?,
        ): ArchiveFormat {
            archiveFormatFromMagic(readMagic(uri))?.let { return it }
            val mime = context.contentResolver.getType(uri)
            val ext = title?.substringAfterLast('.', "")?.lowercase()
            return when {
                ext == "pdf" || mime == "application/pdf" -> ArchiveFormat.Pdf
                ext == "cbt" || ext == "tar" -> ArchiveFormat.Tar
                else -> ArchiveFormat.Zip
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
                        if (cursor.moveToFirst() && cursor.columnCount > 0) {
                            cursor.getString(0)
                        } else {
                            null
                        }
                    }
            }.getOrNull()

        private companion object {
            const val MAGIC_BYTE_COUNT = 8
        }
    }
