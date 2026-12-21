package com.jpishimwe.yatta.data.scan

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.github.junrar.Archive
import com.jpishimwe.yatta.reader.source.ChannelVolumeManager
import com.jpishimwe.yatta.reader.source.SeekableChannelOpener
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarFile
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.nio.channels.SeekableByteChannel

/**
 * Low-level archive-to-CBZ entry copiers used by [ConvertComicWorker]. Opens the raw archive
 * library directly (never through `ComicSource`) so original entry names, `ComicInfo.xml`, and any
 * sidecars are copied byte-for-byte into [tempFile] without re-encoding.
 */
internal object ArchiveToCbzConverter {
    fun convertRar(
        contentResolver: ContentResolver,
        uri: Uri,
        tempFile: File,
    ): Boolean {
        val pfd = contentResolver.openFileDescriptor(uri, "r") ?: return false
        pfd.use {
            // Read RAR via a seekable channel (ChannelVolumeManager) rather than Archive(stream),
            // which would buffer the entire archive into RAM and OOM on large CBRs.
            val opener =
                SeekableChannelOpener {
                    ParcelFileDescriptor
                        .AutoCloseInputStream(pfd)
                        .channel as SeekableByteChannel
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

    fun convertSevenZip(
        contentResolver: ContentResolver,
        uri: Uri,
        tempFile: File,
    ): Boolean {
        val pfd =
            contentResolver.openFileDescriptor(uri, "r")
                ?: throw FileNotFoundException(uri.toString())
        pfd.use {
            val channel =
                ParcelFileDescriptor
                    .AutoCloseInputStream(pfd)
                    .channel as SeekableByteChannel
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

    fun convertTar(
        contentResolver: ContentResolver,
        uri: Uri,
        tempFile: File,
    ): Boolean {
        val pfd =
            contentResolver.openFileDescriptor(uri, "r")
                ?: throw FileNotFoundException(uri.toString())
        pfd.use {
            val channel =
                ParcelFileDescriptor
                    .AutoCloseInputStream(pfd)
                    .channel as SeekableByteChannel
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
