package com.jpishimwe.yatta.data

import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.SeriesEntity
import com.jpishimwe.yatta.data.metadata.TextNormalizer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SeriesRenormalizer
    @Inject
    constructor(
        private val seriesDao: SeriesDao,
        private val comicDao: ComicDao,
        private val appSettingsStore: AppSettingsStore,
    ) {
        suspend fun renormalizeIfNeeded() {
            if (appSettingsStore.isSeriesRenormalized()) return

            val allSeries = seriesDao.getAll()
            val groupedByLibrary = allSeries.groupBy { it.libraryId }

            for ((_, librarySeries) in groupedByLibrary) {
                val groupedByFoldedKey = librarySeries.groupBy { TextNormalizer.fold(it.name) }
                for ((foldedKey, seriesGroup) in groupedByFoldedKey) {
                    if (seriesGroup.isEmpty() || foldedKey.isBlank()) continue

                    if (seriesGroup.size == 1) {
                        val single = seriesGroup.first()
                        if (single.nameKey != foldedKey) {
                            seriesDao.update(single.copy(nameKey = foldedKey))
                        }
                    } else {
                        // Collision: merge group into survivor
                        val scoredSeries =
                            seriesGroup.map { s ->
                                val count = comicDao.countForSeries(s.id)
                                Triple(s, count, s.fetchedJson != null)
                            }

                        // Pick survivor: prefer matched series (fetchedJson != null), then highest comic count, then lowest id
                        val survivor =
                            scoredSeries
                                .maxWithOrNull(
                                    compareBy<Triple<SeriesEntity, Int, Boolean>> { it.third }
                                        .thenBy { it.second }
                                        .thenByDescending { -it.first.id },
                                )?.first ?: seriesGroup.first()

                        for (member in seriesGroup) {
                            if (member.id != survivor.id) {
                                comicDao.reassignSeriesId(member.id, survivor.id)
                                seriesDao.deleteById(member.id)
                            }
                        }

                        seriesDao.update(survivor.copy(nameKey = foldedKey))
                    }
                }
            }

            appSettingsStore.setSeriesRenormalized(true)
        }
    }
