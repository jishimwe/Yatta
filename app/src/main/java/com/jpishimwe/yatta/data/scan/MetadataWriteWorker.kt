package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.metadata.write.MetadataApplier
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import com.jpishimwe.yatta.di.IoDispatcher
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

private const val TAG = "MetadataWriteWorker"

/**
 * Batch write-back for a confirmed [MetadataWritePlan]: writes each comic's `ComicInfo.xml` via
 * [MetadataWriter], then reconciles Room immediately (per-file for instant UI feedback; the series
 * rename/merge once, only if at least one write succeeded — so Room never diverges from what's
 * actually on disk). Finally enqueues a re-scan: the rewritten files' `contentSignature` (byte size)
 * changed, so the incremental-scan guard re-parses them and picks up the new `ComicInfo.xml`.
 */
@HiltWorker
class MetadataWriteWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val libraryRepository: LibraryRepository,
        private val metadataWriter: MetadataWriter,
        private val workManager: WorkManager,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : CoroutineWorker(context, params) {
        companion object {
            const val KEY_SERIES_ID = "series_id"
            const val KEY_PLAN_PATH = "plan_path"
            const val KEY_DONE = "done"
            const val KEY_TOTAL = "total"
            const val KEY_FAILED = "failed"
            const val KEY_ERROR = "error"
        }

        override suspend fun doWork(): Result =
            withContext(ioDispatcher) {
                val planPath =
                    inputData.getString(KEY_PLAN_PATH)
                        ?: return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(R.string.error_missing_write_plan),
                            ),
                        )
                val planFile = File(planPath)
                val plan =
                    runCatching {
                        Json.decodeFromString(MetadataWritePlan.serializer(), planFile.readText())
                    }.getOrNull()
                        ?: return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(R.string.error_corrupt_write_plan),
                            ),
                        )

                var done = 0
                var succeeded = 0
                var failed = 0
                setProgress(workDataOf(KEY_DONE to 0, KEY_TOTAL to plan.items.size))

                for (item in plan.items) {
                    val metadata = MetadataApplier.buildComicMetadata(plan.series, item)
                    val writeResult =
                        runCatching {
                            metadataWriter.writeMetadata(Uri.parse(item.uri), item.format, metadata)
                        }.getOrElse { e ->
                            Log.e(TAG, "writeMetadata threw for ${item.uri}", e)
                            MetadataWriteResult.Failed(e.message ?: "error")
                        }

                    if (writeResult is MetadataWriteResult.Success) {
                        succeeded++
                        val issueNumber =
                            if (item.applySeriesOnly) {
                                null
                            } else {
                                item.matchedVolume
                                    ?.toFloatOrNull()
                            }
                        libraryRepository.updateComicAfterMetadataWriteBack(
                            comicId = item.comicId,
                            seriesName = plan.series.title,
                            issueNumber = issueNumber,
                        )
                    } else {
                        failed++
                        Log.w(TAG, "Write failed for ${item.uri}: $writeResult")
                    }
                    done++
                    setProgress(
                        workDataOf(
                            KEY_DONE to done,
                            KEY_TOTAL to plan.items.size,
                            KEY_FAILED to failed,
                        ),
                    )
                }

                if (succeeded > 0) {
                    libraryRepository.reconcileSeriesMetadata(
                        seriesId = plan.seriesId,
                        libraryId = plan.libraryId,
                        canonicalName = plan.series.title,
                        readingDirection = plan.series.readingDirection?.name,
                        mangadexId = plan.series.id,
                        metadataSource = "MangaDex",
                        summary = plan.series.summary,
                        status = plan.series.status,
                    )
                }

                planFile.delete()

                if (succeeded > 0) {
                    val library = runCatching { libraryRepository.getFirstLibrary() }.getOrNull()
                    if (library != null) {
                        workManager.enqueue(
                            OneTimeWorkRequestBuilder<LibraryScanWorker>()
                                .setInputData(
                                    workDataOf(
                                        LibraryScanWorker.KEY_LIBRARY_ID to library.id,
                                        LibraryScanWorker.KEY_ROOT_URI to library.rootUri,
                                    ),
                                ).build(),
                        )
                    }
                }

                val outputData =
                    workDataOf(KEY_DONE to done, KEY_TOTAL to plan.items.size, KEY_FAILED to failed)
                if (succeeded == 0 && plan.items.isNotEmpty()) {
                    Result.failure(
                        workDataOf(
                            KEY_DONE to done,
                            KEY_TOTAL to plan.items.size,
                            KEY_FAILED to failed,
                            KEY_ERROR to
                                applicationContext.getString(R.string.error_all_writes_failed),
                        ),
                    )
                } else {
                    Result.success(outputData)
                }
            }
    }
