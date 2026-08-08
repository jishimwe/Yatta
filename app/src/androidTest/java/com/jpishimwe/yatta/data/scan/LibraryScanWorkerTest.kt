package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import androidx.hilt.work.HiltWorkerFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.YattaDatabase
import com.jpishimwe.yatta.di.DatabaseModule
import com.jpishimwe.yatta.di.TestDatabaseSupport
import com.jpishimwe.yatta.di.ThumbnailsDir
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [LibraryScanWorker]'s unchanged-file fast path, via [TestListenableWorkerBuilder] + a real
 * (in-memory) Room database — the same Hilt setup as [MetadataWriteWorkerTest].
 *
 * `doWork()` itself can't be driven here: `walkTree()` needs a real SAF `DocumentsProvider`, which
 * the test-layer design doc's "Known gaps" section documents as blocked (`MANAGE_DOCUMENTS` is
 * `signature|privileged`, and a test-declared provider is hosted in a separate UID). `collectMetadata`
 * is widened to `internal` so this test can call it directly with a hand-built [ComicCandidate],
 * sidestepping the tree walk entirely — the fast path never needs to open the file, only sniff its
 * format header, and that already degrades gracefully to extension-based detection on a URI that
 * doesn't resolve (see [sniffArchiveFormat]).
 */
@UninstallModules(DatabaseModule::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class LibraryScanWorkerTest {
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
    lateinit var pageExtractionCache: PageExtractionCache

    @Inject
    lateinit var pageThumbnailStore: PageThumbnailStore

    private lateinit var context: Context

    @Before
    fun setUp() {
        hiltRule.inject()
        context = ApplicationProvider.getApplicationContext()
    }

    private fun buildWorker(): LibraryScanWorker =
        TestListenableWorkerBuilder<LibraryScanWorker>(context)
            .setWorkerFactory(workerFactory)
            .build()

    @Test
    fun unchangedFile_backfillsNullYearAndEdition_fromTheFilename() =
        runTest {
            val libraryId =
                libraryRepository.addLibraryRoot(
                    "content://heal-fixture",
                    "Heal Library",
                )
            val seriesId = libraryRepository.upsertSeries(libraryId, "Naruto", null)
            val comicUri = "content://heal-fixture/document/naruto-v01"
            libraryRepository.upsertComic(
                seriesId = seriesId,
                fileUri = comicUri,
                comicHash = "hash-heal-backfill",
                format = "CBZ",
                pageCount = 2,
                title = null,
                seriesName = "Naruto",
                issueNumber = 1f,
                contentSignature = 42L,
                numberKind = null,
                year = null,
                edition = null,
            )

            val candidate =
                ComicCandidate(
                    uri = Uri.parse(comicUri),
                    displayName = "Naruto (V01) (2006) [Deluxe Edition].cbz",
                    contentSignature = 42L,
                    isFolder = false,
                )

            val scanned = buildWorker().collectMetadata(candidate)

            assertNotNull("expected the fast path to return a healed row", scanned)
            assertEquals("Volume", scanned?.numberKind)
            assertEquals(2006, scanned?.year)
            assertEquals("Deluxe Edition", scanned?.edition)
        }

    @Test
    fun unchangedFile_leavesAnExistingYearAndEditionUntouched() =
        runTest {
            val libraryId =
                libraryRepository.addLibraryRoot(
                    "content://heal-fixture-2",
                    "Heal Library 2",
                )
            val seriesId = libraryRepository.upsertSeries(libraryId, "Naruto", null)
            val comicUri = "content://heal-fixture-2/document/naruto-v01"
            libraryRepository.upsertComic(
                seriesId = seriesId,
                fileUri = comicUri,
                comicHash = "hash-heal-preserve",
                format = "CBZ",
                pageCount = 2,
                title = null,
                seriesName = "Naruto",
                issueNumber = 1f,
                contentSignature = 42L,
                numberKind = "Chapter",
                year = 1999,
                edition = "Omnibus",
            )

            // The filename disagrees with the stored row on every field — proving the fast path
            // trusts the richer, already-stored evidence (e.g. ComicInfo.xml) over the filename.
            val candidate =
                ComicCandidate(
                    uri = Uri.parse(comicUri),
                    displayName = "Naruto (V01) (2006) [Deluxe Edition].cbz",
                    contentSignature = 42L,
                    isFolder = false,
                )

            val scanned = buildWorker().collectMetadata(candidate)

            assertNotNull(scanned)
            assertEquals("Chapter", scanned?.numberKind)
            assertEquals(1999, scanned?.year)
            assertEquals("Omnibus", scanned?.edition)
        }

    @Test
    fun changedContentSignature_evictsBothCachesForTheStoredHash() =
        runTest {
            val libraryId =
                libraryRepository.addLibraryRoot(
                    "content://evict-fixture",
                    "Evict Library",
                )
            val seriesId = libraryRepository.upsertSeries(libraryId, "Naruto", null)
            val comicUri = "content://evict-fixture/document/naruto-v01"
            val comicHash = "hash-evict-me"
            libraryRepository.upsertComic(
                seriesId = seriesId,
                fileUri = comicUri,
                comicHash = comicHash,
                format = "CBZ",
                pageCount = 2,
                title = null,
                seriesName = "Naruto",
                issueNumber = 1f,
                contentSignature = 42L,
                numberKind = null,
                year = null,
                edition = null,
            )

            // Seed both caches under this comic's hash before the file "changes".
            pageExtractionCache.getOrPut(comicHash, 0) { it.writeBytes(ByteArray(10)) }
            pageThumbnailStore.getOrCreate(comicHash, 0) { dest ->
                dest.writeBytes(ByteArray(10))
                true
            }
            assertNotNull(pageExtractionCache.get(comicHash, 0))
            assertNotNull(pageThumbnailStore.getOrCreate(comicHash, 0) { false })

            // Same URI, a different content signature — the "known comic, file changed" case.
            val candidate =
                ComicCandidate(
                    uri = Uri.parse(comicUri),
                    displayName = "Naruto (V01).cbz",
                    contentSignature = 999L,
                    isFolder = false,
                )

            // The fixture URI doesn't resolve to a real archive, so opening it for a full re-scan
            // fails and collectMetadata returns null — irrelevant here, eviction happens before
            // that open attempt is ever made.
            buildWorker().collectMetadata(candidate)

            assertNull(pageExtractionCache.get(comicHash, 0))
            assertNull(pageThumbnailStore.getOrCreate(comicHash, 0) { false })
        }
}
