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

    /** [SeriesWithStats.matched] (match-review-diff plan Stage 4) — derived from
     * `fetched_json IS NOT NULL`, so it flips the moment a match is confirmed and never needs its
     * own write path. */
    @Test
    fun seriesWithStatsMatchedReflectsFetchedJson() =
        runTest {
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://a", displayName = "A", addedAt = 1L),
                )
            val seriesId = seriesDao.upsertSeries(libId, "monster", "Monster", null)
            comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesId,
                    fileUri = "content://comic1",
                    comicHash = "hash1",
                    format = "CBZ",
                    pageCount = 20,
                    addedAt = 1L,
                    updatedAt = 1L,
                    contentSignature = 100L,
                ),
            )

            val beforeMatch = seriesDao.getSeriesWithStatsById(seriesId).first()
            assertNotNull(beforeMatch)
            assertEquals(false, beforeMatch!!.matched)

            val entity = seriesDao.getById(seriesId)!!
            seriesDao.update(entity.copy(fetchedJson = """{"id":"manga-1"}"""))

            val afterMatch = seriesDao.getSeriesWithStatsById(seriesId).first()
            assertNotNull(afterMatch)
            assertEquals(true, afterMatch!!.matched)
        }

    @Test
    fun seriesCoverQueryWithReadProgress() =
        runTest {
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://a", displayName = "A", addedAt = 1L),
                )
            val seriesId = seriesDao.upsertSeries(libId, "batman", "Batman", null)

            // Insert 3 comics in the series
            val comicId1 =
                comicDao.upsertComic(
                    ComicEntity(
                        seriesId = seriesId,
                        fileUri = "content://comic1",
                        comicHash = "hash1",
                        format = "CBZ",
                        pageCount = 20,
                        addedAt = 1L,
                        updatedAt = 1L,
                        contentSignature = 100L,
                    ),
                )
            val comicId2 =
                comicDao.upsertComic(
                    ComicEntity(
                        seriesId = seriesId,
                        fileUri = "content://comic2",
                        comicHash = "hash2",
                        format = "CBZ",
                        pageCount = 20,
                        addedAt = 2L,
                        updatedAt = 2L,
                        contentSignature = 200L,
                    ),
                )
            val comicId3 =
                comicDao.upsertComic(
                    ComicEntity(
                        seriesId = seriesId,
                        fileUri = "content://comic3",
                        comicHash = "hash3",
                        format = "CBZ",
                        pageCount = 20,
                        addedAt = 3L,
                        updatedAt = 3L,
                        contentSignature = 300L,
                    ),
                )

            // Set thumbnails
            comicDao.updateCoverThumb(comicId1, "/thumbs/comic1.jpg")
            comicDao.updateCoverThumb(comicId2, "/thumbs/comic2.jpg")
            comicDao.updateCoverThumb(comicId3, "/thumbs/comic3.jpg")

            // Set the series cover fallback (comic1)
            seriesDao.setCoverComicId(seriesId, comicId1)

            // Case 1: Unread. Should fall back to comicId1 cover.
            val statsUnread = seriesDao.getSeriesWithStatsById(seriesId).first()
            assertNotNull(statsUnread)
            assertEquals("/thumbs/comic1.jpg", statsUnread!!.coverThumbPath)

            // Case 2: In progress on middle volume (comic2).
            // irp.completed = 0 AND irp.page > 0
            val progress2 =
                ReadProgressEntity(
                    comicHash = "hash2",
                    page = 5,
                    readingMode = "Single",
                    direction = "Ltr",
                    fitMode = "Screen",
                    completed = false,
                    lastReadAt = 500L,
                )
            readProgressDao.upsert(progress2)

            val statsInProgress = seriesDao.getSeriesWithStatsById(seriesId).first()
            assertNotNull(statsInProgress)
            assertEquals("/thumbs/comic2.jpg", statsInProgress!!.coverThumbPath)

            // Case 3: In progress on another volume (comic3) with a later lastReadAt.
            val progress3 =
                ReadProgressEntity(
                    comicHash = "hash3",
                    page = 1,
                    readingMode = "Single",
                    direction = "Ltr",
                    fitMode = "Screen",
                    completed = false,
                    lastReadAt = 600L,
                )
            readProgressDao.upsert(progress3)

            val statsInProgressMore = seriesDao.getSeriesWithStatsById(seriesId).first()
            assertNotNull(statsInProgressMore)
            assertEquals("/thumbs/comic3.jpg", statsInProgressMore!!.coverThumbPath)

            // Case 4: Fully read (completed = true or completed = 1).
            // Both comic2 and comic3 are completed now.
            readProgressDao.upsert(progress2.copy(completed = true, lastReadAt = 700L))
            readProgressDao.upsert(progress3.copy(completed = true, lastReadAt = 800L))

            val statsCompleted = seriesDao.getSeriesWithStatsById(seriesId).first()
            assertNotNull(statsCompleted)
            assertEquals("/thumbs/comic1.jpg", statsCompleted!!.coverThumbPath)
        }

    /** Per-library facts for the Manage Libraries sheet (polish-18 task 20) — a series with zero
     * comics (an empty scan artifact) must not inflate the series count, matching every other
     * series-listing query's own `HAVING COUNT(DISTINCT c.id) > 0` filter. */
    @Test
    fun libraryStatsCountComicsAndNonEmptySeriesPerRoot() =
        runTest {
            val libA =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://lib-a", displayName = "A", addedAt = 1L),
                )
            val libB =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://lib-b", displayName = "B", addedAt = 1L),
                )
            val seriesA1 = seriesDao.upsertSeries(libA, "batman", "Batman", null)
            val seriesA2 = seriesDao.upsertSeries(libA, "empty", "Empty Series", null)
            val seriesB1 = seriesDao.upsertSeries(libB, "xmen", "X-Men", null)

            comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesA1,
                    fileUri = "content://a1-1",
                    comicHash = "a1-1",
                    format = "CBZ",
                    pageCount = 20,
                    addedAt = 1L,
                    updatedAt = 1L,
                    contentSignature = 1L,
                ),
            )
            comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesA1,
                    fileUri = "content://a1-2",
                    comicHash = "a1-2",
                    format = "CBZ",
                    pageCount = 20,
                    addedAt = 1L,
                    updatedAt = 1L,
                    contentSignature = 2L,
                ),
            )
            // seriesA2 stays empty — must not count toward libA's series total.
            comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesB1,
                    fileUri = "content://b1-1",
                    comicHash = "b1-1",
                    format = "CBZ",
                    pageCount = 20,
                    addedAt = 1L,
                    updatedAt = 1L,
                    contentSignature = 3L,
                ),
            )

            assertEquals(2, comicDao.getComicCountForLibrary(libA).first())
            assertEquals(1, seriesDao.getSeriesCountForLibrary(libA).first())
            assertEquals(1, comicDao.getComicCountForLibrary(libB).first())
            assertEquals(1, seriesDao.getSeriesCountForLibrary(libB).first())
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
    fun comicUpsertPreservesLockedFieldsOnRescan() =
        runTest {
            // Regression for unified-modals D3/§5: locked_fields is policy, not derived from the
            // file, so a rescan's upsertComic must not clobber it back to "" on a re-upsert.
            val libId =
                libraryDao.insert(
                    LibraryEntity(rootUri = "content://f", displayName = "F", addedAt = 1L),
                )
            val seriesId = seriesDao.upsertSeries(libId, "claymore", "Claymore", null)
            val comicId =
                comicDao.upsertComic(
                    ComicEntity(
                        seriesId = seriesId,
                        fileUri = "content://comic-locks",
                        comicHash = "hash-locks",
                        format = "CBZ",
                        pageCount = 182,
                        addedAt = 1L,
                        updatedAt = 1L,
                        contentSignature = 100L,
                    ),
                )
            comicDao.setLockedFields(comicId, "Writer,Genre")

            // A rescan re-upserts with fresh content (byte size changed) but says nothing about locks.
            comicDao.upsertComic(
                ComicEntity(
                    seriesId = seriesId,
                    fileUri = "content://comic-locks",
                    comicHash = "hash-locks",
                    format = "CBZ",
                    pageCount = 182,
                    addedAt = 1L,
                    updatedAt = 2L,
                    contentSignature = 150L,
                ),
            )

            assertEquals("Writer,Genre", comicDao.getLockedFields(comicId))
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
