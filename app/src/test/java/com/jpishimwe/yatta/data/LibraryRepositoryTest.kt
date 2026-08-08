package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.ComicWithProgressData
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.LibraryEntity
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.ReadProgressEntity
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.SeriesEntity
import com.jpishimwe.yatta.data.scan.CoverThumbnailStore
import com.jpishimwe.yatta.model.RelinkResult
import io.mockk.Ordering
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LibraryRepositoryTest {
    private val libraryDao = mockk<LibraryDao>()
    private val seriesDao = mockk<SeriesDao>()
    private val comicDao = mockk<ComicDao>()
    private val readProgressDao = mockk<ReadProgressDao>()
    private val coverThumbnailStore = mockk<CoverThumbnailStore>()
    private val repository =
        LibraryRepository(libraryDao, seriesDao, comicDao, readProgressDao, coverThumbnailStore)

    @Test
    fun `addLibraryRoot appends a new root rather than replacing an existing one`() =
        runTest {
            coEvery { libraryDao.getByUri("content://root-b") } returns null
            coEvery { libraryDao.insert(any()) } returns 2L

            val id = repository.addLibraryRoot("content://root-b", "More comics")

            assertEquals(2L, id)
            coVerify(exactly = 0) { libraryDao.deleteById(any()) }
            coVerify {
                libraryDao.insert(
                    match { it.rootUri == "content://root-b" && it.displayName == "More comics" },
                )
            }
        }

    @Test
    fun `addLibraryRoot is idempotent on an already-added uri`() =
        runTest {
            val existing =
                LibraryEntity(id = 1L, rootUri = "content://root-a", displayName = "A", addedAt = 0)
            coEvery { libraryDao.getByUri("content://root-a") } returns existing

            val id = repository.addLibraryRoot("content://root-a", "A")

            assertEquals(1L, id)
            coVerify(exactly = 0) { libraryDao.insert(any()) }
        }

    @Test
    fun `removeLibrary delegates to the DAO, relying on FK cascade for series and comics`() =
        runTest {
            coEvery { libraryDao.deleteById(1L) } returns Unit

            repository.removeLibrary(1L)

            coVerify { libraryDao.deleteById(1L) }
        }

    @Test
    fun `getLibraryForSeries resolves the series' own root, not just any root`() =
        runTest {
            val seriesUnderRootB = SeriesEntity(id = 20L, libraryId = 2L, name = "X", nameKey = "x")
            val rootB =
                LibraryEntity(id = 2L, rootUri = "content://root-b", displayName = "B", addedAt = 1)
            coEvery { seriesDao.getById(20L) } returns seriesUnderRootB
            coEvery { libraryDao.getById(2L) } returns rootB

            val library = repository.getLibraryForSeries(20L)

            assertEquals(2L, library?.id)
            assertEquals("content://root-b", library?.rootUri)
        }

    @Test
    fun `getLibraryForSeries returns null when the series no longer exists`() =
        runTest {
            coEvery { seriesDao.getById(404L) } returns null

            assertEquals(null, repository.getLibraryForSeries(404L))
        }

    @Test
    fun `reconcile with no name-key collision renames the same row`() =
        runTest {
            val existing =
                SeriesEntity(
                    id = 5,
                    libraryId = 1,
                    name = "berserk deluxe",
                    nameKey = "berserk deluxe",
                )
            coEvery { seriesDao.getById(5) } returns existing
            coEvery { seriesDao.getByNameKey(1, "berserk") } returns null
            coEvery { seriesDao.update(any()) } returns Unit
            coEvery { comicDao.updateSeriesNameForSeriesId(5, "Berserk") } returns Unit

            val finalId =
                repository.reconcileSeriesMetadata(
                    seriesId = 5,
                    libraryId = 1,
                    canonicalName = "Berserk",
                    readingDirection = "Rtl",
                    mangadexId = "manga-1",
                    metadataSource = "MangaDex",
                    summary = "A dark fantasy.",
                    status = "ongoing",
                    fetchedJson = "{}",
                )

            assertEquals(5L, finalId)
            coVerify { comicDao.updateSeriesNameForSeriesId(5, "Berserk") }
            coVerify {
                seriesDao.update(
                    match {
                        it.id == 5L &&
                            it.name == "Berserk" &&
                            it.nameKey == "berserk" &&
                            it.readingDirection == "Rtl" &&
                            it.mangadexId == "manga-1" &&
                            it.metadataSource == "MangaDex" &&
                            it.summary == "A dark fantasy." &&
                            it.status == "ongoing"
                    },
                )
            }
        }

    @Test
    fun `reconcile preserves existing reading direction when new value is null`() =
        runTest {
            val existing =
                SeriesEntity(
                    id = 5,
                    libraryId = 1,
                    name = "X",
                    nameKey = "x",
                    readingDirection = "Ltr",
                )
            coEvery { seriesDao.getById(5) } returns existing
            coEvery { seriesDao.getByNameKey(1, "x") } returns null
            coEvery { seriesDao.update(any()) } returns Unit
            coEvery { comicDao.updateSeriesNameForSeriesId(5, "X") } returns Unit

            repository.reconcileSeriesMetadata(5, 1, "X", null, "id", "MangaDex", null, null, "{}")

            coVerify { seriesDao.update(match { it.readingDirection == "Ltr" }) }
        }

    @Test
    fun `reconcile with a colliding row moves comics and updates the surviving row`() =
        runTest {
            val renamed =
                SeriesEntity(
                    id = 5,
                    libraryId = 1,
                    name = "berserk deluxe",
                    nameKey = "berserk deluxe",
                )
            val colliding =
                SeriesEntity(
                    id = 9,
                    libraryId = 1,
                    name = "Berserk",
                    nameKey = "berserk",
                    summary = "old summary",
                )
            coEvery { seriesDao.getById(5) } returns renamed
            coEvery { seriesDao.getByNameKey(1, "berserk") } returns colliding
            coEvery { comicDao.reassignSeriesId(5, 9) } returns Unit
            coEvery { comicDao.updateSeriesNameForSeriesId(5, "Berserk") } returns Unit
            coEvery { seriesDao.update(any()) } returns Unit

            val finalId =
                repository.reconcileSeriesMetadata(
                    seriesId = 5,
                    libraryId = 1,
                    canonicalName = "Berserk",
                    readingDirection = "Rtl",
                    mangadexId = "manga-1",
                    metadataSource = "MangaDex",
                    summary = "New summary",
                    status = "ongoing",
                    fetchedJson = "{}",
                )

            assertEquals(9L, finalId)
            coVerify(ordering = Ordering.ORDERED) {
                comicDao.reassignSeriesId(5, 9)
                seriesDao.update(
                    match {
                        it.id == 9L && it.mangadexId == "manga-1" && it.summary == "New summary"
                    },
                )
            }
        }

    @Test
    fun `reconcile does not touch a series row that no longer exists`() =
        runTest {
            coEvery { seriesDao.getById(404) } returns null

            val finalId =
                repository.reconcileSeriesMetadata(
                    404,
                    1,
                    "X",
                    null,
                    "id",
                    "MangaDex",
                    null,
                    null,
                    "{}",
                )

            assertEquals(404L, finalId)
        }

    @Test
    fun `updateComicAfterMetadataWriteBack delegates to ComicDao`() =
        runTest {
            coEvery { comicDao.updateAfterMetadataWriteBack(1, "Berserk", 5f) } returns Unit

            repository.updateComicAfterMetadataWriteBack(1, "Berserk", 5f)

            coVerify { comicDao.updateAfterMetadataWriteBack(1, "Berserk", 5f) }
        }

    @Test
    fun `markComicRead upserts a completed row at the last page, preserving existing mode`() =
        runTest {
            coEvery { readProgressDao.getByHash("hash1") } returns
                ReadProgressEntity(
                    comicHash = "hash1",
                    page = 5,
                    readingMode = "WebtoonVertical",
                    direction = "Rtl",
                    fitMode = "Width",
                    completed = false,
                    lastReadAt = 100L,
                )
            coEvery { readProgressDao.upsert(any()) } returns Unit

            repository.markComicRead("hash1", pageCount = 120)

            coVerify {
                readProgressDao.upsert(
                    match {
                        it.comicHash == "hash1" &&
                            it.page == 119 &&
                            it.readingMode == "WebtoonVertical" &&
                            it.direction == "Rtl" &&
                            it.fitMode == "Width" &&
                            it.completed
                    },
                )
            }
        }

    @Test
    fun `markComicRead defaults reading mode when no prior progress exists`() =
        runTest {
            coEvery { readProgressDao.getByHash("hash1") } returns null
            coEvery { readProgressDao.upsert(any()) } returns Unit

            repository.markComicRead("hash1", pageCount = 10)

            coVerify {
                readProgressDao.upsert(
                    match {
                        it.page == 9 &&
                            it.readingMode == "Single" &&
                            it.direction == "Ltr" &&
                            it.fitMode == "Screen" &&
                            it.completed &&
                            // The fabricated Ltr is a placeholder, never a user pin.
                            !it.directionPinned
                    },
                )
            }
        }

    @Test
    fun `markComicRead preserves an existing direction pin`() =
        runTest {
            coEvery { readProgressDao.getByHash("hash1") } returns
                ReadProgressEntity(
                    comicHash = "hash1",
                    page = 5,
                    readingMode = "Single",
                    direction = "Rtl",
                    fitMode = "Screen",
                    completed = false,
                    lastReadAt = 100L,
                    directionPinned = true,
                )
            coEvery { readProgressDao.upsert(any()) } returns Unit

            repository.markComicRead("hash1", pageCount = 120)

            // REPLACE-on-conflict upsert: omitting this field would silently wipe a genuine user pin.
            coVerify {
                readProgressDao.upsert(
                    match { it.direction == "Rtl" && it.directionPinned },
                )
            }
        }

    @Test
    fun `clearCoverThumbnails deletes files before nulling the DB column`() =
        runTest {
            coEvery { coverThumbnailStore.clear() } returns Unit
            coEvery { comicDao.clearAllCoverThumbPaths() } returns Unit

            repository.clearCoverThumbnails()

            // Files-then-column (D4/Risks): a mid-operation failure must never leave Room pointing
            // at a file that's already gone.
            coVerify(ordering = Ordering.ORDERED) {
                coverThumbnailStore.clear()
                comicDao.clearAllCoverThumbPaths()
            }
        }

    @Test
    fun `markComicUnread deletes the progress row`() =
        runTest {
            coEvery { readProgressDao.deleteByHash("hash1") } returns Unit

            repository.markComicUnread("hash1")

            coVerify { readProgressDao.deleteByHash("hash1") }
        }

    private fun comicWithProgressData(
        id: Long,
        hash: String,
        pageCount: Int,
    ) = ComicWithProgressData(
        comicId = id,
        seriesId = 1L,
        fileUri = "content://file/$id",
        comicHash = hash,
        format = "CBZ",
        pageCount = pageCount,
        coverThumbPath = null,
        title = "Issue $id",
        seriesName = "Berserk",
        issueNumber = id.toFloat(),
        addedAt = 0L,
        progressPage = null,
        progressMode = null,
        progressDir = null,
        progressFit = null,
        progressCompleted = null,
        progressLastReadAt = null,
    )

    @Test
    fun `markSeriesRead marks every comic in the series read`() =
        runTest {
            every { comicDao.getComicsWithProgressForSeries(7L) } returns
                flowOf(
                    listOf(
                        comicWithProgressData(1, "hash1", 10),
                        comicWithProgressData(2, "hash2", 20),
                    ),
                )
            coEvery { readProgressDao.getByHash(any()) } returns null
            coEvery { readProgressDao.upsert(any()) } returns Unit

            repository.markSeriesRead(7L)

            coVerify { readProgressDao.upsert(match { it.comicHash == "hash1" && it.page == 9 }) }
            coVerify { readProgressDao.upsert(match { it.comicHash == "hash2" && it.page == 19 }) }
        }

    @Test
    fun `markSeriesUnread clears progress for every comic in the series`() =
        runTest {
            every { comicDao.getComicsWithProgressForSeries(7L) } returns
                flowOf(
                    listOf(
                        comicWithProgressData(1, "hash1", 10),
                        comicWithProgressData(2, "hash2", 20),
                    ),
                )
            coEvery { readProgressDao.deleteByHash(any()) } returns Unit

            repository.markSeriesUnread(7L)

            coVerify { readProgressDao.deleteByHash("hash1") }
            coVerify { readProgressDao.deleteByHash("hash2") }
        }

    // --- re-link (saf-grant-recovery) ---

    private fun library(
        id: Long,
        uri: String,
        name: String = "Comics",
    ) = LibraryEntity(id = id, rootUri = uri, displayName = name, addedAt = 0)

    @Test
    fun `relink re-points the root in place and never deletes`() =
        runTest {
            coEvery { libraryDao.getById(1L) } returns library(1L, "content://old")
            coEvery { libraryDao.getByUri("content://new") } returns null
            coEvery { libraryDao.updateRoot(any(), any(), any()) } returns Unit

            val result = repository.relinkLibrary(1L, "content://new", "Comics")

            assertEquals(RelinkResult.Success, result)
            coVerify { libraryDao.updateRoot(1L, "content://new", "Comics") }
            // The whole point: deleting would cascade away every series, comic and progress row.
            coVerify(exactly = 0) { libraryDao.deleteById(any()) }
            coVerify(exactly = 0) { libraryDao.insert(any()) }
        }

    @Test
    fun `re-picking the same folder is a no-op update`() =
        runTest {
            coEvery { libraryDao.getById(1L) } returns library(1L, "content://same")

            val result = repository.relinkLibrary(1L, "content://same", "Comics")

            assertEquals(RelinkResult.Success, result)
            // Nothing in Room changed — the grant is what the picker restored.
            coVerify(exactly = 0) { libraryDao.updateRoot(any(), any(), any()) }
        }

    @Test
    fun `relinking onto another root reports the clash instead of violating the unique index`() =
        runTest {
            coEvery { libraryDao.getById(1L) } returns library(1L, "content://old")
            coEvery { libraryDao.getByUri("content://taken") } returns
                library(2L, "content://taken", "Manga")

            val result = repository.relinkLibrary(1L, "content://taken", "Manga")

            assertEquals(RelinkResult.AlreadyLinked("Manga"), result)
            coVerify(exactly = 0) { libraryDao.updateRoot(any(), any(), any()) }
        }

    @Test
    fun `relinking a row removed while the picker was open reports NotFound`() =
        runTest {
            coEvery { libraryDao.getById(9L) } returns null

            assertEquals(RelinkResult.NotFound, repository.relinkLibrary(9L, "content://new", "X"))
            coVerify(exactly = 0) { libraryDao.updateRoot(any(), any(), any()) }
        }
}
