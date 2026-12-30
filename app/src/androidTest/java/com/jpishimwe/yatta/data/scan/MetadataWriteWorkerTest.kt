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
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.YattaDatabase
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteItem
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.di.DatabaseModule
import com.jpishimwe.yatta.di.TestDatabaseSupport
import com.jpishimwe.yatta.di.ThumbnailsDir
import com.jpishimwe.yatta.model.LocalizedTitle
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.TitleLanguage
import com.jpishimwe.yatta.model.TitleSet
import com.jpishimwe.yatta.reader.ComicInfoParser
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.apache.commons.compress.archivers.zip.ZipArchiveEntry
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream
import org.apache.commons.compress.archivers.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [MetadataWriteWorker] via [TestListenableWorkerBuilder] + a real (in-memory) Room database —
 * the worker-level counterpart to `CbzMetadataWriterTest`, which only covers the writer in
 * isolation. This proves the whole chain: Room's `locked_fields` → [MetadataWriter] → the
 * rewritten `ComicInfo.xml` bytes on disk.
 *
 * The plan's `libraryId` is deliberately a value with no matching [LibraryEntity] row (the comic's
 * own series *does* belong to a real library, for Room's foreign-key integrity — just not the one
 * the plan references). `MetadataWriteWorker.doWork()` only gates on `SafPermissions.hasWritePermission`
 * and enqueues the post-write rescan when `libraryRepository.getLibraryById(plan.libraryId)` is
 * non-null; with no matching row, both are skipped. Real `content://` SAF write grants can't be
 * synthesized in a test (same reason `CbzMetadataWriterTest` uses `file://` URIs directly, which
 * `ContentResolver` resolves without a real `DocumentsProvider`), so this is the only way to
 * exercise the write-back path itself without also standing up a fake SAF permission grant.
 */
@UninstallModules(DatabaseModule::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class MetadataWriteWorkerTest {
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

    @Inject
    lateinit var libraryRepository: LibraryRepository

    @Inject
    lateinit var appSettingsStore: AppSettingsStore

    private lateinit var context: Context

    @Before
    fun setUp() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
    }

    private fun buildCbzWithComicInfo(
        dest: File,
        existingComicInfoXml: String,
    ): File {
        ZipArchiveOutputStream(dest.outputStream()).use { zip ->
            zip.putArchiveEntry(ZipArchiveEntry("001.jpg"))
            zip.write(ByteArray(512) { it.toByte() })
            zip.closeArchiveEntry()
            zip.putArchiveEntry(ZipArchiveEntry("002.jpg"))
            zip.write(ByteArray(256) { (it + 1).toByte() })
            zip.closeArchiveEntry()
            zip.putArchiveEntry(ZipArchiveEntry("ComicInfo.xml"))
            zip.write(existingComicInfoXml.toByteArray())
            zip.closeArchiveEntry()
        }
        return dest
    }

    private fun readComicInfo(file: File) =
        ZipFile.builder().setFile(file).get().use { zip ->
            val entry = zip.getEntry("ComicInfo.xml")
            zip.getInputStream(entry).use { ComicInfoParser.parse(it) }
        }

    @Test
    fun writeBack_overlaysFetchedFields_butHonoursLockedOnes() =
        runTest {
            val libraryId = libraryRepository.addLibraryRoot("content://fk-only", "FK Library")
            val seriesId = libraryRepository.upsertSeries(libraryId, "Monster", null)

            val comicFile = File(context.cacheDir, "write-worker-comic.cbz")
            buildCbzWithComicInfo(
                comicFile,
                "<ComicInfo><Series>Old Name</Series><Writer>Original Writer</Writer></ComicInfo>",
            )
            val comicUri = Uri.fromFile(comicFile).toString()

            val comicId =
                libraryRepository.upsertComic(
                    seriesId = seriesId,
                    fileUri = comicUri,
                    comicHash = "hash-write",
                    format = "CBZ",
                    pageCount = 2,
                    title = null,
                    seriesName = "Old Name",
                    issueNumber = 1f,
                    contentSignature = comicFile.length(),
                )
            libraryRepository.setLockedFields(comicId, "Writer")

            val plan =
                MetadataWritePlan(
                    seriesId = seriesId,
                    libraryId = 999_999L, // no matching row — see the class KDoc
                    series =
                        SeriesMetadata(
                            id = "manga-1",
                            title = "Monster (2026 Digital)",
                            coverUrl = null,
                            year = 1994,
                            author = "Naoki Urasawa",
                            artist = "Naoki Urasawa",
                            status = "Completed",
                            demographic = null,
                            summary = "A brilliant surgeon is drawn into a manhunt.",
                            genres = listOf("Thriller", "Mystery"),
                        ),
                    items =
                        listOf(
                            MetadataWriteItem(
                                comicId = comicId,
                                uri = comicUri,
                                format = "CBZ",
                                matchedVolume = "1",
                            ),
                        ),
                )
            val planFile = File(context.cacheDir, "write-plan.json")
            planFile.writeText(Json.encodeToString(MetadataWritePlan.serializer(), plan))

            val worker =
                TestListenableWorkerBuilder<MetadataWriteWorker>(context)
                    .setInputData(
                        workDataOf(
                            MetadataWriteWorker.KEY_PLAN_PATH to planFile.absolutePath,
                        ),
                    ).setWorkerFactory(workerFactory)
                    .build()

            val result = worker.startWork().get()
            assertTrue(
                "expected Result.Success, got $result",
                result == ListenableWorker.Result.success(result.outputData),
            )

            val written = readComicInfo(comicFile)
            assertEquals(
                "Series is not locked — the fetch overlay must win",
                "Monster (2026 Digital)",
                written?.series,
            )
            assertEquals(
                "Writer is locked — the pre-existing value must survive",
                "Original Writer",
                written?.writer,
            )
            assertEquals(1, written?.volume)

            // Room reflects the write back, and the plan file is consumed.
            assertEquals(
                "Monster (2026 Digital)",
                libraryRepository.getComicByUri(comicUri)?.seriesName,
            )
            assertTrue("plan file should be deleted after a successful run", !planFile.exists())

            // The lock itself is policy, not derived from the file — it must survive the write.
            assertEquals(
                setOf(MetadataField.Writer),
                libraryRepository.getLockedFieldsForSeries(seriesId)[comicId],
            )

            comicFile.delete()
        }

    /**
     * A1/D1: the worker must read `AppSettingsStore`'s `titleLanguage` once per run and pass it
     * through to [MetadataApplier][com.jpishimwe.yatta.data.metadata.write.MetadataApplier] — proven
     * here end to end via the actual `<Series>` bytes written to the archive, not by inspecting the
     * call.
     */
    @Test
    fun writeBack_usesTheConfiguredTitleLanguageForTheSeriesTitle() =
        runTest {
            appSettingsStore.setTitleLanguage(TitleLanguage.Romaji)

            val libraryId = libraryRepository.addLibraryRoot("content://fk-only-lang", "FK Library")
            val seriesId = libraryRepository.upsertSeries(libraryId, "Monster", null)

            val comicFile = File(context.cacheDir, "write-worker-comic-lang.cbz")
            buildCbzWithComicInfo(
                comicFile,
                "<ComicInfo><Series>Old Name</Series></ComicInfo>",
            )
            val comicUri = Uri.fromFile(comicFile).toString()

            val comicId =
                libraryRepository.upsertComic(
                    seriesId = seriesId,
                    fileUri = comicUri,
                    comicHash = "hash-write-lang",
                    format = "CBZ",
                    pageCount = 2,
                    title = null,
                    seriesName = "Old Name",
                    issueNumber = 1f,
                    contentSignature = comicFile.length(),
                )

            val plan =
                MetadataWritePlan(
                    seriesId = seriesId,
                    libraryId = 999_998L, // no matching row — see the class KDoc
                    series =
                        SeriesMetadata(
                            id = "manga-2",
                            title = "Monster",
                            coverUrl = null,
                            year = 1994,
                            author = "Naoki Urasawa",
                            artist = "Naoki Urasawa",
                            status = "Completed",
                            demographic = null,
                            summary = null,
                            genres = emptyList(),
                            titles =
                                TitleSet(
                                    canonical = "Monster",
                                    all =
                                        listOf(
                                            LocalizedTitle("en", "Monster"),
                                            LocalizedTitle("ja-ro", "Monsutaa"),
                                        ),
                                ),
                            originalLanguage = "ja",
                        ),
                    items =
                        listOf(
                            MetadataWriteItem(
                                comicId = comicId,
                                uri = comicUri,
                                format = "CBZ",
                                matchedVolume = "1",
                            ),
                        ),
                )
            val planFile = File(context.cacheDir, "write-plan-lang.json")
            planFile.writeText(Json.encodeToString(MetadataWritePlan.serializer(), plan))

            val worker =
                TestListenableWorkerBuilder<MetadataWriteWorker>(context)
                    .setInputData(
                        workDataOf(
                            MetadataWriteWorker.KEY_PLAN_PATH to planFile.absolutePath,
                        ),
                    ).setWorkerFactory(workerFactory)
                    .build()

            val result = worker.startWork().get()
            assertTrue(
                "expected Result.Success, got $result",
                result == ListenableWorker.Result.success(result.outputData),
            )

            val written = readComicInfo(comicFile)
            assertEquals(
                "The configured Romaji title language must reach buildComicMetadata",
                "Monsutaa",
                written?.series,
            )

            comicFile.delete()
        }

    /**
     * #35: withheld write consent (`AppSettingsStore.setWriteMetadataToFiles(false)`) must reach
     * `GatingMetadataWriter` — the same `AppSettingsStore` binding the worker itself reads for
     * title language, proving the gate sits below `MetadataWriteWorker` in the real DI graph rather
     * than needing its own wiring. The archive's bytes must be untouched while Room still reflects
     * the edit and the worker still reports success.
     */
    @Test
    fun writeBack_leavesTheArchiveUntouchedWhenWriteConsentIsWithdrawn() =
        runTest {
            appSettingsStore.setWriteMetadataToFiles(false)

            val libraryId = libraryRepository.addLibraryRoot("content://fk-only-gate", "FK Library")
            val seriesId = libraryRepository.upsertSeries(libraryId, "Monster", null)

            val comicFile = File(context.cacheDir, "write-worker-comic-gate.cbz")
            buildCbzWithComicInfo(
                comicFile,
                "<ComicInfo><Series>Old Name</Series><Writer>Original Writer</Writer></ComicInfo>",
            )
            val comicUri = Uri.fromFile(comicFile).toString()
            val originalBytes = comicFile.readBytes()

            val comicId =
                libraryRepository.upsertComic(
                    seriesId = seriesId,
                    fileUri = comicUri,
                    comicHash = "hash-write-gate",
                    format = "CBZ",
                    pageCount = 2,
                    title = null,
                    seriesName = "Old Name",
                    issueNumber = 1f,
                    contentSignature = comicFile.length(),
                )

            val plan =
                MetadataWritePlan(
                    seriesId = seriesId,
                    libraryId = 999_997L, // no matching row — see the class KDoc
                    series =
                        SeriesMetadata(
                            id = "manga-3",
                            title = "Monster (2026 Digital)",
                            coverUrl = null,
                            year = 1994,
                            author = "Naoki Urasawa",
                            artist = "Naoki Urasawa",
                            status = "Completed",
                            demographic = null,
                            summary = null,
                            genres = emptyList(),
                        ),
                    items =
                        listOf(
                            MetadataWriteItem(
                                comicId = comicId,
                                uri = comicUri,
                                format = "CBZ",
                                matchedVolume = "1",
                            ),
                        ),
                )
            val planFile = File(context.cacheDir, "write-plan-gate.json")
            planFile.writeText(Json.encodeToString(MetadataWritePlan.serializer(), plan))

            val worker =
                TestListenableWorkerBuilder<MetadataWriteWorker>(context)
                    .setInputData(
                        workDataOf(
                            MetadataWriteWorker.KEY_PLAN_PATH to planFile.absolutePath,
                        ),
                    ).setWorkerFactory(workerFactory)
                    .build()

            val result = worker.startWork().get()
            assertTrue(
                "expected Result.Success even though the write was skipped, got $result",
                result == ListenableWorker.Result.success(result.outputData),
            )

            assertTrue(
                "the archive's bytes must be untouched when write consent is withdrawn",
                originalBytes.contentEquals(comicFile.readBytes()),
            )
            assertEquals(
                "Room must still reflect the edit — only the file write is withheld",
                "Monster (2026 Digital)",
                libraryRepository.getComicByUri(comicUri)?.seriesName,
            )
            assertTrue("plan file should be deleted after a successful run", !planFile.exists())

            comicFile.delete()
        }
}
