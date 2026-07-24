package com.jpishimwe.yatta.data.metadata.write

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ReadingDirection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Collections

/**
 * Real-file instrumented tests for [CbzMetadataWriter] — run via `.\gradlew.bat
 * connectedAndroidTest` on a device/emulator. Uses a `file://` URI directly: `ContentResolver`
 * resolves that scheme without a real `DocumentsProvider`, so this exercises the exact
 * open/rewrite/replace path production code takes over a SAF `content://` document.
 */
class CbzMetadataWriterTest {
    private lateinit var context: Context
    private lateinit var writer: CbzMetadataWriter

    private val page1 = ByteArray(4096) { (it % 251).toByte() }
    private val page2 = ByteArray(2048) { (it % 199).toByte() }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        writer = CbzMetadataWriter(context, Dispatchers.IO)
    }

    private fun buildCbz(
        file: File,
        includeComicInfo: Boolean = false,
    ) {
        ZipArchiveOutputStream(file.outputStream()).use { zipOut ->
            zipOut.putArchiveEntry(ZipArchiveEntry("001.jpg"))
            zipOut.write(page1)
            zipOut.closeArchiveEntry()
            zipOut.putArchiveEntry(ZipArchiveEntry("002.jpg"))
            zipOut.write(page2)
            zipOut.closeArchiveEntry()
            if (includeComicInfo) {
                zipOut.putArchiveEntry(ZipArchiveEntry("ComicInfo.xml"))
                zipOut.write("<ComicInfo><Series>Old</Series></ComicInfo>".toByteArray())
                zipOut.closeArchiveEntry()
            }
        }
    }

    private fun entryNames(file: File): List<String> =
        ZipFile.builder().setFile(file).get().use { zip ->
            Collections.list(zip.entries).map { it.name }
        }

    private fun readEntry(
        file: File,
        name: String,
    ): ByteArray =
        ZipFile.builder().setFile(file).get().use { zip ->
            val entry = zip.getEntry(name)
            zip.getInputStream(entry).use { it.readBytes() }
        }

    @Test
    fun writeMetadata_preservesPageBytesAndAddsComicInfo() =
        runTest {
            val file = File(context.cacheDir, "test_no_comicinfo.cbz")
            buildCbz(file, includeComicInfo = false)
            val uri = Uri.fromFile(file)

            val result =
                writer.writeMetadata(
                    uri = uri,
                    format = "CBZ",
                    metadata = ComicMetadata(pageCount = 2, series = "Monster", issueNumber = 1f),
                )

            assertTrue(result is MetadataWriteResult.Success)
            val names = entryNames(file)
            assertEquals(setOf("001.jpg", "002.jpg", "ComicInfo.xml"), names.toSet())
            assertArrayEquals(page1, readEntry(file, "001.jpg"))
            assertArrayEquals(page2, readEntry(file, "002.jpg"))

            file.delete()
        }

    @Test
    fun writeMetadata_replacesExistingComicInfo_notDuplicated() =
        runTest {
            val file = File(context.cacheDir, "test_with_comicinfo.cbz")
            buildCbz(file, includeComicInfo = true)
            val uri = Uri.fromFile(file)

            val result =
                writer.writeMetadata(
                    uri = uri,
                    format = "CBZ",
                    metadata =
                        ComicMetadata(
                            pageCount = 2,
                            series = "Monster",
                            readingDirection = ReadingDirection.Rtl,
                        ),
                )

            assertTrue(result is MetadataWriteResult.Success)
            val names = entryNames(file)
            assertEquals(1, names.count { it == "ComicInfo.xml" })
            assertEquals(3, names.size)

            file.delete()
        }

    @Test
    fun writeMetadata_nonCbzFormat_isUnsupported() =
        runTest {
            val file = File(context.cacheDir, "test_pdf_passthrough.cbz")
            buildCbz(file)
            val uri = Uri.fromFile(file)
            val originalBytes = file.readBytes()

            val result =
                writer.writeMetadata(
                    uri = uri,
                    format = "PDF",
                    metadata = ComicMetadata(pageCount = 2),
                )

            assertTrue(result is MetadataWriteResult.UnsupportedFormat)
            assertArrayEquals(originalBytes, file.readBytes())

            file.delete()
        }

    @Test
    fun writeMetadata_corruptSource_leavesOriginalUntouched() =
        runTest {
            val file = File(context.cacheDir, "test_corrupt.cbz")
            file.writeBytes("not a zip file".toByteArray())
            val originalBytes = file.readBytes()
            val uri = Uri.fromFile(file)

            val result =
                writer.writeMetadata(
                    uri = uri,
                    format = "CBZ",
                    metadata = ComicMetadata(pageCount = 0),
                )

            assertFalse(result is MetadataWriteResult.Success)
            assertArrayEquals(originalBytes, file.readBytes())

            file.delete()
        }

    /**
     * NOT EXECUTED in this session (no device/emulator available) — compiled-only via
     * `compileDebugAndroidTestKotlin`, consistent with the other gaps already noted in this file.
     *
     * The bug this guards: a scanlation repack that is really RAR but named `.cbz` used to be
     * stored as `Comic.format = "CBZ"`, so write-back trusted that string, opened a Commons
     * Compress `ZipFile` over RAR bytes, and crashed with a raw `ZipException`. `CbzMetadataWriter`
     * now sniffs the leading bytes itself before opening a `ZipFile`, independent of whatever
     * `format` Room handed it, and returns [MetadataWriteResult.UnsupportedFormat] instead.
     */
    @Test
    fun writeMetadata_rarBytesNamedCbz_isUnsupportedAndLeavesOriginalUntouched() =
        runTest {
            val file = File(context.cacheDir, "test_rar_mislabelled.cbz")
            // "Rar!" + RAR4 tail (0x1A, 0x07, 0x00) — enough for archiveFormatFromMagic to say Rar,
            // not a real archive body; the writer must never get far enough to care.
            file.writeBytes(byteArrayOf(0x52, 0x61, 0x72, 0x21, 0x1A, 0x07, 0x00, 0x00))
            val originalBytes = file.readBytes()
            val uri = Uri.fromFile(file)

            val result =
                writer.writeMetadata(
                    uri = uri,
                    // Room stored "CBZ" here (the pre-fix extension-based scan label) — the writer's
                    // own magic-byte guard must override it rather than trusting the string.
                    format = "CBZ",
                    metadata = ComicMetadata(pageCount = 0),
                )

            assertTrue(result is MetadataWriteResult.UnsupportedFormat)
            assertArrayEquals(originalBytes, file.readBytes())

            file.delete()
        }
}
