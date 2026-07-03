package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.SeriesEntity
import io.mockk.Ordering
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LibraryRepositoryTest {
    private val libraryDao = mockk<LibraryDao>()
    private val seriesDao = mockk<SeriesDao>()
    private val comicDao = mockk<ComicDao>()
    private val repository = LibraryRepository(libraryDao, seriesDao, comicDao)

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

            repository.reconcileSeriesMetadata(5, 1, "X", null, "id", "MangaDex", null, null)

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
                repository.reconcileSeriesMetadata(404, 1, "X", null, "id", "MangaDex", null, null)

            assertEquals(404L, finalId)
        }

    @Test
    fun `updateComicAfterMetadataWriteBack delegates to ComicDao`() =
        runTest {
            coEvery { comicDao.updateAfterMetadataWriteBack(1, "Berserk", 5f) } returns Unit

            repository.updateComicAfterMetadataWriteBack(1, "Berserk", 5f)

            coVerify { comicDao.updateAfterMetadataWriteBack(1, "Berserk", 5f) }
        }
}
