package com.jpishimwe.yatta.data

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.data.scan.MetadataWriteWorker
import com.jpishimwe.yatta.model.MetadataWriteState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists a confirmed [MetadataWritePlan] to a cache-file (WorkData is size-limited — see the
 * plan's Approach §5) and enqueues [MetadataWriteWorker], mirroring [ScanRepository]'s WorkInfo
 * progress-flow pattern so `SeriesDetailScreen` can reuse the same progress-banner shape.
 */
@Singleton
class MetadataWriteRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val workManager: WorkManager,
    ) {
        fun enqueueWriteBack(plan: MetadataWritePlan) {
            val planFile =
                File(
                    context.cacheDir,
                    "metadata_write_${plan.seriesId}_${System.currentTimeMillis()}.json",
                )
            planFile.writeText(Json.encodeToString(MetadataWritePlan.serializer(), plan))

            val request =
                OneTimeWorkRequestBuilder<MetadataWriteWorker>()
                    .setInputData(
                        workDataOf(
                            MetadataWriteWorker.KEY_SERIES_ID to plan.seriesId,
                            MetadataWriteWorker.KEY_PLAN_PATH to planFile.absolutePath,
                        ),
                    ).build()
            workManager.enqueueUniqueWork(
                uniqueWorkName(plan.seriesId),
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun writeState(seriesId: Long): Flow<MetadataWriteState> =
            workManager
                .getWorkInfosForUniqueWorkFlow(uniqueWorkName(seriesId))
                .map { infos ->
                    val info = infos.firstOrNull()
                    when (info?.state) {
                        WorkInfo.State.RUNNING -> {
                            MetadataWriteState(
                                running = true,
                                done = info.progress.getInt(MetadataWriteWorker.KEY_DONE, 0),
                                total = info.progress.getInt(MetadataWriteWorker.KEY_TOTAL, 0),
                                failed = info.progress.getInt(MetadataWriteWorker.KEY_FAILED, 0),
                            )
                        }
                        WorkInfo.State.FAILED -> {
                            MetadataWriteState(
                                running = false,
                                done = info.outputData.getInt(MetadataWriteWorker.KEY_DONE, 0),
                                total = info.outputData.getInt(MetadataWriteWorker.KEY_TOTAL, 0),
                                failed = info.outputData.getInt(MetadataWriteWorker.KEY_FAILED, 0),
                                error = info.outputData.getString(MetadataWriteWorker.KEY_ERROR),
                            )
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            MetadataWriteState(
                                running = false,
                                done = info.outputData.getInt(MetadataWriteWorker.KEY_DONE, 0),
                                total = info.outputData.getInt(MetadataWriteWorker.KEY_TOTAL, 0),
                                failed = info.outputData.getInt(MetadataWriteWorker.KEY_FAILED, 0),
                            )
                        }
                        else -> MetadataWriteState(running = false)
                    }
                }

        private fun uniqueWorkName(seriesId: Long) = "metadata_write_$seriesId"
    }
