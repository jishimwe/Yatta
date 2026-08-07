package com.jpishimwe.yatta.data

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.YattaDatabase
import com.jpishimwe.yatta.di.DatabaseModule
import com.jpishimwe.yatta.di.TestDatabaseSupport
import com.jpishimwe.yatta.di.ThumbnailsDir
import com.jpishimwe.yatta.model.RelinkResult
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [LibraryRepository] over a real (in-memory) Room database, injected exactly the way production
 * code gets it — the multiple-library-roots union queries and mark-read/unread at both comic and
 * series scope shipped with no on-device verification (see the multiple-library-roots design doc),
 * so this is the first time any of it has actually run.
 */
@UninstallModules(DatabaseModule::class)
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class LibraryRepositoryAndroidTest {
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
    lateinit var repository: LibraryRepository

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun seriesAndComics_stayScopedToTheirOwnLibraryRoot() =
        runTest {
            val libA = repository.addLibraryRoot("content://root-a", "Root A")
            val libB = repository.addLibraryRoot("content://root-b", "Root B")

            val seriesA = repository.upsertSeries(libA, "Batman", null)
            val seriesB = repository.upsertSeries(libB, "X-Men", null)

            repository.upsertComic(
                seriesId = seriesA,
                fileUri = "content://a/1",
                comicHash = "a1",
                format = "CBZ",
                pageCount = 20,
                title = null,
                seriesName = "Batman",
                issueNumber = 1f,
                contentSignature = 1L,
            )
            repository.upsertComic(
                seriesId = seriesB,
                fileUri = "content://b/1",
                comicHash = "b1",
                format = "CBZ",
                pageCount = 20,
                title = null,
                seriesName = "X-Men",
                issueNumber = 1f,
                contentSignature = 2L,
            )

            val seriesInA = repository.getSeriesForLibrary(libA).first()
            assertEquals(1, seriesInA.size)
            assertEquals("Batman", seriesInA.single().name)

            val seriesInB = repository.getSeriesForLibrary(libB).first()
            assertEquals(1, seriesInB.size)
            assertEquals("X-Men", seriesInB.single().name)

            // The union view sees both roots — but each root's own view never leaks the other's row.
            val allSeries = repository.getAllSeries().first()
            assertEquals(setOf("Batman", "X-Men"), allSeries.map { it.name }.toSet())
        }

    @Test
    fun relinkLibrary_repointsTheRootWithoutDetachingAnything() =
        runTest {
            val lib = repository.addLibraryRoot("content://old-root", "Comics")
            val series = repository.upsertSeries(lib, "Batman", null)
            val comicId =
                repository.upsertComic(
                    seriesId = series,
                    fileUri = "content://old-root/1",
                    comicHash = "h1",
                    format = "CBZ",
                    pageCount = 20,
                    title = null,
                    seriesName = "Batman",
                    issueNumber = 1f,
                    contentSignature = 1L,
                )
            repository.markComicRead("h1", 20)

            val result = repository.relinkLibrary(lib, "content://new-root", "Comics")

            assertEquals(RelinkResult.Success, result)
            // Same row id, so the FK cascade never fired.
            val libraries = repository.getLibraries().first()
            assertEquals(1, libraries.size)
            assertEquals(lib, libraries.single().id)
            assertEquals("content://new-root", libraries.single().rootUri)
            // …and everything beneath it is still attached, read progress included.
            assertEquals(1, repository.getSeriesForLibrary(lib).first().size)
            val comic = repository.getComicWithProgressById(comicId).first()
            assertNotNull(comic?.progress)
            assertTrue(comic!!.progress!!.completed)
        }

    @Test
    fun relinkLibrary_refusesToCollideWithAnotherRoot() =
        runTest {
            val libA = repository.addLibraryRoot("content://root-a", "A")
            repository.addLibraryRoot("content://root-b", "B")

            // `libraries.root_uri` is uniquely indexed — this must report, not throw.
            val result = repository.relinkLibrary(libA, "content://root-b", "B")

            assertTrue(result is RelinkResult.AlreadyLinked)
            assertEquals("B", (result as RelinkResult.AlreadyLinked).existingName)
            assertEquals(
                "content://root-a",
                repository
                    .getLibraries()
                    .first()
                    .first { it.id == libA }
                    .rootUri,
            )
        }

    @Test
    fun addLibraryRoot_appendsRootsAndIsIdempotentOnTheSameUri() =
        runTest {
            val first = repository.addLibraryRoot("content://same", "First name")
            val second = repository.addLibraryRoot("content://same", "Second name (ignored)")
            assertEquals("re-adding the same root URI must return the existing row", first, second)

            val other = repository.addLibraryRoot("content://different", "Other")
            assertNotEquals(first, other)

            assertEquals(2, repository.getLibraries().first().size)
        }

    @Test
    fun getLibraryForSeries_resolvesTheSeriesOwnRoot_notNecessarilyTheFirstAdded() =
        runTest {
            val libFirst = repository.addLibraryRoot("content://first", "First")
            val libSecond = repository.addLibraryRoot("content://second", "Second")
            val seriesInSecond = repository.upsertSeries(libSecond, "Vinland Saga", null)

            val resolved = repository.getLibraryForSeries(seriesInSecond)
            assertEquals(libSecond, resolved?.id)
            assertNotEquals(libFirst, resolved?.id)
        }

    @Test
    fun markComicRead_thenUnread_roundTripsThroughReadProgress() =
        runTest {
            val lib = repository.addLibraryRoot("content://progress", "Lib")
            val series = repository.upsertSeries(lib, "Monster", null)
            val comicId =
                repository.upsertComic(
                    seriesId = series,
                    fileUri = "content://progress/1",
                    comicHash = "hash-progress",
                    format = "CBZ",
                    pageCount = 18,
                    title = null,
                    seriesName = "Monster",
                    issueNumber = 1f,
                    contentSignature = 1L,
                )

            assertNull(repository.getComicWithProgressById(comicId).first()?.progress)

            repository.markComicRead("hash-progress", pageCount = 18)
            val afterRead = repository.getComicWithProgressById(comicId).first()
            assertNotNull(afterRead?.progress)
            assertTrue(afterRead!!.progress!!.completed)
            assertEquals(17, afterRead.progress!!.page)

            repository.markComicUnread("hash-progress")
            assertNull(
                "unread has no partial state to keep — the row should be gone entirely",
                repository.getComicWithProgressById(comicId).first()?.progress,
            )
        }

    @Test
    fun markSeriesRead_thenUnread_scopesToThatSeriesOnly() =
        runTest {
            val libA = repository.addLibraryRoot("content://series-scope-a", "A")
            val libB = repository.addLibraryRoot("content://series-scope-b", "B")
            val seriesA = repository.upsertSeries(libA, "Claymore", null)
            val seriesB = repository.upsertSeries(libB, "Berserk", null)

            val comicA1 =
                repository.upsertComic(
                    seriesA,
                    "content://ca1",
                    "hash-ca1",
                    "CBZ",
                    20,
                    null,
                    "Claymore",
                    1f,
                    1L,
                )
            val comicA2 =
                repository.upsertComic(
                    seriesA,
                    "content://ca2",
                    "hash-ca2",
                    "CBZ",
                    20,
                    null,
                    "Claymore",
                    2f,
                    2L,
                )
            val comicB1 =
                repository.upsertComic(
                    seriesB,
                    "content://cb1",
                    "hash-cb1",
                    "CBZ",
                    20,
                    null,
                    "Berserk",
                    1f,
                    3L,
                )

            repository.markSeriesRead(seriesA)

            assertTrue(
                repository
                    .getComicWithProgressById(comicA1)
                    .first()!!
                    .progress!!
                    .completed,
            )
            assertTrue(
                repository
                    .getComicWithProgressById(comicA2)
                    .first()!!
                    .progress!!
                    .completed,
            )
            assertNull(
                "marking series A read must not touch series B, even across library roots",
                repository.getComicWithProgressById(comicB1).first()?.progress,
            )

            repository.markSeriesUnread(seriesA)
            assertNull(repository.getComicWithProgressById(comicA1).first()?.progress)
            assertNull(repository.getComicWithProgressById(comicA2).first()?.progress)
        }

    @Test
    fun libraryStats_countPerRoot_doNotMixAcrossRoots() =
        runTest {
            val libA = repository.addLibraryRoot("content://stats-a", "A")
            val libB = repository.addLibraryRoot("content://stats-b", "B")
            val seriesA = repository.upsertSeries(libA, "Vagabond", null)
            repository.upsertComic(
                seriesA,
                "content://sa1",
                "hash-sa1",
                "CBZ",
                20,
                null,
                "Vagabond",
                1f,
                1L,
            )
            repository.upsertComic(
                seriesA,
                "content://sa2",
                "hash-sa2",
                "CBZ",
                20,
                null,
                "Vagabond",
                2f,
                2L,
            )
            val seriesB = repository.upsertSeries(libB, "Vinland", null)
            repository.upsertComic(
                seriesB,
                "content://sb1",
                "hash-sb1",
                "CBZ",
                20,
                null,
                "Vinland",
                1f,
                3L,
            )

            val statsA = repository.getLibraryStats(libA).first()
            val statsB = repository.getLibraryStats(libB).first()
            assertEquals(2, statsA.comicCount)
            assertEquals(1, statsA.seriesCount)
            assertEquals(1, statsB.comicCount)
            assertEquals(1, statsB.seriesCount)
        }
}
