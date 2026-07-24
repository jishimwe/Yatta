package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import com.jpishimwe.yatta.reader.ArchiveFormat
import com.jpishimwe.yatta.reader.archiveFormatFromMagic

/** Enough leading bytes to discriminate ZIP/RAR4/RAR5/7z/PDF — mirrors `ComicSourceFactory`. */
private const val MAGIC_BYTE_COUNT = 8

/**
 * Maps a sniffed [ArchiveFormat] to the `Comic.format` string Room stores. Pure and Android-free —
 * unit-testable directly against byte arrays (see `ArchiveFormatDetectorTest`).
 *
 * [ArchiveFormat.Tar] and a `null` (unrecognised/too-short header) both return `null`: TAR has no
 * reliable magic, so the caller must fall back to the file extension either way.
 */
fun formatStringForMagic(header: ByteArray?): String? =
    when (archiveFormatFromMagic(header)) {
        ArchiveFormat.Zip -> "CBZ"
        ArchiveFormat.Rar, ArchiveFormat.Rar5 -> "CBR"
        ArchiveFormat.SevenZip -> "CB7"
        ArchiveFormat.Pdf -> "PDF"
        ArchiveFormat.Tar, null -> null
    }

/**
 * Reads [uri]'s leading bytes to detect its true archive container, independent of the (often
 * mislabelled, e.g. a RAR repacked as `.cbz`) file extension. Returns `null` on any read failure
 * (revoked permission, deleted file, empty stream) or an unrecognised/TAR header, so the caller
 * falls back to extension-based detection.
 */
fun sniffArchiveFormat(
    context: Context,
    uri: Uri,
): String? {
    val header =
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readNBytes(MAGIC_BYTE_COUNT) }
        }.getOrNull()
    return formatStringForMagic(header)
}
