package com.jpishimwe.yatta.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DaoTest {
    private lateinit var db: YattaDatabase
    private lateinit var libraryDao: LibraryDao
    private lateinit var seriesDao: SeriesDao
    private lateinit var comicDao: ComicDao
    private lateinit var readProgressDao: ReadProgressDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db =
            Room
                .inMemoryDatabaseBuilder(context, YattaDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        libraryDao = db.libraryDao()
        seriesDao = db.seriesDao()
        comicDao = db.comicDao()
        readProgressDao = db.readProgressDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ── LibraryDao ────────────────────────────────────────────────────────────

    @Test
    fun libraryInsertAndGetAll() =
        runTest {
            val id =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://foo", displayName = "Comics", addedAt = 1L),
                )
            assertTrue(id > 0)
            val all = libraryDao.getAll().first()
            assertEquals(1, all.size)
            assertEquals("Comics", all[0].displayName)
        }

    @Test
    fun libraryInsertDuplicateUriIgnored() =
        runTest {
            libraryDao.insert(
                LibraryEntity(rootUri = "content://foo", displayName = "A", addedAt = 1L),
            )
            val id2 =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://foo", displayName = "B", addedAt = 2L),
                )
            // IGNORE strategy → -1 return value and only one row
            assertEquals(-1L, id2)
            assertEquals(1, libraryDao.getAll().first().size)
        }

    @Test
    fun libraryDeleteById() =
        runTest {
            val id =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://bar", displayName = "X", addedAt = 1L),
                )
            libraryDao.deleteById(id)
            assertTrue(libraryDao.getAll().first().isEmpty())
        }

    // ── SeriesDao ─────────────────────────────────────────────────────────────

    @Test
    fun seriesUpsertInsertsThenUpdates() =
        runTest {
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://a", displayName = "A", addedAt = 1L),
                )
            val id1 = seriesDao.upsertSeries(libId, "batman", "Batman", null)
            val id2 = seriesDao.upsertSeries(libId, "batman", "BATMAN", "RTL")
            assertEquals(id1, id2) // same row
            val entity = seriesDao.getById(id1)!!
            assertEquals("BATMAN", entity.name)
            assertEquals("RTL", entity.readingDirection)
        }

    @Test
    fun seriesCascadeDeleteOnLibraryDelete() =
        runTest {
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://c", displayName = "C", addedAt = 1L),
                )
            seriesDao.upsertSeries(libId, "xmen", "X-Men", null)
            libraryDao.deleteById(libId)
            val series = seriesDao.getSeriesForLibrary(libId).first()
            assertTrue(series.isEmpty())
        }

    // ── ComicDao ──────────────────────────────────────────────────────────────

    @Test
    fun comicUpsertInsertsThenPreservesThumb() =
        runTest {
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://d", displayName = "D", addedAt = 1L),
                )
            val seriesId = seriesDao.upsertSeries(libId, "spider", "Spider-Man", null)
            val comicId =
                comicDao.upsertComic(
                    ComicEntity(
                        seriesId = seriesId,
                        fileUri = "content://comic1",
                        comicHash = "hash1",
                        format = "CBZ",
                        pageCount = 22,
                        addedAt = 1L,
                        updatedAt = 1L,
                        contentSignature = 1000L,
                    ),
                )
            comicDao.updateCoverThumb(comicId, "/files/thumbs/hash1.jpg")
            // Upsert again with same URI
            val comicId2 =
                comicDao.upsertComic(
                    ComicEntity(
                        seriesId = seriesId,
                        fileUri = "content://comic1",
                        comicHash = "hash1",
                        format = "CBZ",
                        pageCount = 24,
                        addedAt = 1L,
                        updatedAt = 2L,
                        contentSignature = 1100L,
                    ),
                )
            assertEquals(comicId, comicId2)
            val entity = comicDao.getByUri("content://comic1")!!
            assertEquals(24, entity.pageCount)
        }

    @Test
    fun comicCascadeDeleteOnSeriesDelete() =
        runTest {
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://e", displayName = "E", addedAt = 1L),
                )
            val seriesId = seriesDao.upsertSeries(libId, "avengers", "Avengers", null)
            comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesId,
                    fileUri = "content://comic2",
                    comicHash = "hash2",
                    format = "CBZ",
                    pageCount = 30,
                    addedAt = 1L,
                    updatedAt = 1L,
                    contentSignature = 999L,
                ),
            )
            libraryDao.deleteById(libId)
            assertNull(comicDao.getByUri("content://comic2"))
        }

    // ── ReadProgressDao ───────────────────────────────────────────────────────

    @Test
    fun readProgressUpsertAndLoad() =
        runTest {
            val entity =
                ReadProgressEntity(
                    comicHash = "abc",
                    page = 5,
                    readingMode = "Single",
                    direction = "Ltr",
                    fitMode = "Screen",
                    completed = false,
                    lastReadAt = 100L,
                )
            readProgressDao.upsert(entity)
            val loaded = readProgressDao.getByHash("abc")
            assertNotNull(loaded)
            assertEquals(5, loaded!!.page)
        }

    @Test
    fun readProgressUpsertReplaces() =
        runTest {
            readProgressDao.upsert(
                ReadProgressEntity("xyz", 1, "Single", "Ltr", "Screen", false, 1L),
            )
            readProgressDao.upsert(
                ReadProgressEntity("xyz", 10, "Spread", "Rtl", "Width", true, 2L),
            )
            val loaded = readProgressDao.getByHash("xyz")!!
            assertEquals(10, loaded.page)
            assertEquals(true, loaded.completed)
        }

    @Test
    fun readProgressDeleteByHash() =
        runTest {
            readProgressDao.upsert(
                ReadProgressEntity("del", 3, "Single", "Ltr", "Screen", false, 1L),
            )
            readProgressDao.deleteByHash("del")
            assertNull(readProgressDao.getByHash("del"))
        }
}
