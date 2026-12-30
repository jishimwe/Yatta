package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorkerFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.workDataOf
import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.YattaDatabase
import com.jpishimwe.yatta.di.DatabaseModule
import com.jpishimwe.yatta.di.TestDatabaseSupport
import com.jpishimwe.yatta.di.ThumbnailsDir
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.test.runTest
import org.apache.commons.compress.archivers.sevenz.SevenZArchiveEntry
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [ConvertComicWorker] via [TestListenableWorkerBuilder], repacking real CBT and CB7 archives (real
 * encoders, not headers) into CBZ in place — the same real-file `file://` technique
 * `CbzMetadataWriterTest` and [MetadataWriteWorkerTest] use, since `ContentResolver` resolves that
 * scheme without a real `DocumentsProvider`.
 *
 * No CBR case: junrar (this project's only RAR reader) has no encoder, so a real CBR fixture can't
 * be produced at test time the way the CBT/CB7 ones below are — the archive-formats work already
 * reverse-engineered a hand-built RAR4 fixture for its own unit tests, which is out of scope to
 * duplicate here.
 *
 * The comic is never inserted into Room under the URI this test converts, so
 * `libraryRepository.getComicByUri(...)` resolves to null and the worker's post-success
 * `LibraryScanWorker` enqueue is skipped — see [MetadataWriteWorkerTest]'s KDoc for why sidestepping
 * a real scan/permission path is the right call for a focused conversion test, not a workaround for
 * a limitation.
 */
@UninstallModules(DatabaseModule::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ConvertComicWorkerTest {
    @Module
    @InstallIn(SingletonComponent::class)
    object TestDatabaseModule {
        @Provides
        @Singleton
        fun provideDatabase(
            @ApplicationContext context: Context,
        ): YattaDatabase = TestDatabaseSupport.inMemoryDatabase(context)

        @Provides
        fun provideLibraryDao(db: YattaDatabase): LibraryDao = db.libraryDao()

        @Provides
        fun provideSeriesDao(db: YattaDatabase): SeriesDao = db.seriesDao()

        @Provides
        fun provideComicDao(db: YattaDatabase): ComicDao = db.comicDao()

        @Provides
        fun provideReadProgressDao(db: YattaDatabase): ReadProgressDao = db.readProgressDao()

        @Provides
        @Singleton
        fun provideWorkManager(
            @ApplicationContext context: Context,
        ): WorkManager = TestDatabaseSupport.workManager(context)

        @Provides
        @Singleton
        @ThumbnailsDir
        fun provideThumbnailsDir(
            @ApplicationContext context: Context,
        ): File = TestDatabaseSupport.thumbnailsDir(context)
    }

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    private lateinit var context: Context

    private val page1 = ByteArray(4096) { (it % 251).toByte() }
    private val page2 = ByteArray(2048) { (it % 199).toByte() }

    @Before
    fun setUp() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
    }

    private fun runConvert(file: File): ListenableWorker.Result {
        val worker =
            TestListenableWorkerBuilder<ConvertComicWorker>(context)
                .setInputData(
                    workDataOf(ConvertComicWorker.KEY_COMIC_URI to Uri.fromFile(file).toString()),
                ).setWorkerFactory(workerFactory)
                .build()
        return worker.startWork().get()
    }

    private fun assertConvertedToZip(file: File) {
        val header = file.inputStream().use { it.readNBytes(2) }
        assertEquals(0x50, header[0].toInt() and 0xFF)
        assertEquals(0x4B, header[1].toInt() and 0xFF)

        ZipFile.builder().setFile(file).get().use { zip ->
            val names = Collections.list(zip.entries).map { it.name }.toSet()
            assertEquals(setOf("001.jpg", "002.jpg"), names)
            assertArrayEquals(
                page1,
                zip.getInputStream(zip.getEntry("001.jpg")).use { it.readBytes() },
            )
            assertArrayEquals(
                page2,
                zip.getInputStream(zip.getEntry("002.jpg")).use { it.readBytes() },
            )
        }
    }

    @Test
    fun convertsARealTarArchive_toCbzInPlace_byteIdenticalEntries() =
        runTest {
            val cbtFile = File(context.cacheDir, "convert-real.cbt")
            TarArchiveOutputStream(cbtFile.outputStream()).use { tar ->
                listOf("001.jpg" to page1, "002.jpg" to page2).forEach { (name, bytes) ->
                    val entry = TarArchiveEntry(name)
                    entry.size = bytes.size.toLong()
                    tar.putArchiveEntry(entry)
                    tar.write(bytes)
                    tar.closeArchiveEntry()
                }
            }

            val result = runConvert(cbtFile)
            assertTrue(
                "expected Result.Success, got $result",
                result == ListenableWorker.Result.success(),
            )
            assertConvertedToZip(cbtFile)

            cbtFile.delete()
        }

    @Test
    fun convertsARealSevenZipArchive_toCbzInPlace_byteIdenticalEntries() =
        runTest {
            val cb7File = File(context.cacheDir, "convert-real.cb7")
            SevenZOutputFile(cb7File).use { sevenZ ->
                listOf("001.jpg" to page1, "002.jpg" to page2).forEach { (name, bytes) ->
                    val entry = SevenZArchiveEntry()
                    entry.name = name
                    entry.size = bytes.size.toLong()
                    sevenZ.putArchiveEntry(entry)
                    sevenZ.write(bytes)
                    sevenZ.closeArchiveEntry()
                }
            }

            val result = runConvert(cb7File)
            assertTrue(
                "expected Result.Success, got $result",
                result == ListenableWorker.Result.success(),
            )
            assertConvertedToZip(cb7File)

            cb7File.delete()
        }
}
