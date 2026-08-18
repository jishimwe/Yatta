package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.metadata.write.MetadataApplier
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteItem
import com.jpishimwe.yatta.data.metadata.write.MetadataWritePlan
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.toLockedFields
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSourceFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

private const val TAG = "MetadataWriteWorker"

/** `Comic.format` for an unpacked directory — the one format that opens as a [ComicInput.Folder]. */
private const val FORMAT_FOLDER = "FOLDER"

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
        private val comicSourceFactory: ComicSourceFactory,
        private val scanRepository: ScanRepository,
        private val appSettingsStore: AppSettingsStore,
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

                // Fail fast (before touching any archive) if the library folder is a legacy
                // read-only SAF grant — otherwise every write silently returns "Write-back to
                // storage failed" and the user retries forever with no idea it's a permission issue.
                // A plan is always scoped to one series, so it already carries its own libraryId —
                // no ambiguity even with a second root present.
                val library =
                    runCatching {
                        libraryRepository.getLibraryById(
                            plan.libraryId,
                        )
                    }.getOrNull()
                if (library != null &&
                    !SafPermissions.hasWritePermission(
                        applicationContext.contentResolver,
                        Uri.parse(library.rootUri),
                    )
                ) {
                    planFile.delete()
                    return@withContext Result.failure(
                        workDataOf(
                            KEY_ERROR to
                                applicationContext.getString(R.string.error_no_write_permission),
                        ),
                    )
                }

                // Read once per run, not per item (A1/D1) — a preference changed mid-run shouldn't
                // split one write-back across two languages.
                val titleLanguage = appSettingsStore.settings.first().titleLanguage

                var done = 0
                var succeeded = 0
                var failed = 0
                setProgress(workDataOf(KEY_DONE to 0, KEY_TOTAL to plan.items.size))

                for (rawItem in plan.items) {
                    // Read fresh from Room rather than trusting anything baked into the plan JSON —
                    // a lock toggled after the plan was built (but before this worker runs) must
                    // still take effect (D3/D5).
                    val item =
                        rawItem.copy(
                            lockedFields =
                                libraryRepository
                                    .getLockedFields(
                                        rawItem.comicId,
                                    ).toLockedFields(),
                        )
                    val metadata =
                        MetadataApplier.buildComicMetadata(
                            plan.series,
                            item,
                            existing = readExistingMetadata(item),
                            titleLanguage = titleLanguage,
                        )
                    // Deliberately no PageExtractionCache/PageThumbnailStore eviction here (unlike
                    // ConvertComicWorker's write-back): this only rewrites the ComicInfo.xml entry,
                    // the page images are byte-identical, so evicting would force a needless
                    // full re-extract after every metadata write-back.
                    val writeResult =
                        runCatching {
                            metadataWriter.writeMetadata(Uri.parse(item.uri), item.format, metadata)
                        }.getOrElse { e ->
                            Log.e(TAG, "writeMetadata threw for ${item.uri}", e)
                            MetadataWriteResult.Failed(e.message ?: "error")
                        }

                    // SkippedByPreference (#35) counts as applied for Room's purposes — the user
                    // withheld consent for the file, not for the edit itself.
                    if (writeResult is MetadataWriteResult.Success ||
                        writeResult is MetadataWriteResult.SkippedByPreference
                    ) {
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
                        // "What the last fetch returned" (D4) — the sheet's reset-to-fetched reads
                        // this back per comic, deserialized.
                        fetchedJson = Json.encodeToString(SeriesMetadata.serializer(), plan.series),
                    )
                }

                planFile.delete()

                if (succeeded > 0 && library != null) {
                    // Reconcile the DB to the rewritten files. Route through ScanRepository so this
                    // reuses the single unique "library_scan" work — deduped with a manual scan and
                    // visible in the library banner — instead of stacking an invisible parallel
                    // full-library scan on every write-back.
                    scanRepository.startScan(library.id, library.rootUri)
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

        /**
         * The comic's current `ComicInfo.xml`, so [MetadataApplier] can overlay onto it rather than
         * replace it — see that class for what gets destroyed otherwise.
         *
         * Best-effort by design: a comic with no `ComicInfo.xml` (the common case) returns null, and
         * so does an unreadable archive. Neither is a reason to abandon the write — a null existing
         * simply means there is nothing to preserve, which is exactly the old behavior.
         */
        private suspend fun readExistingMetadata(item: MetadataWriteItem): ComicMetadata? {
            val uri = Uri.parse(item.uri)
            val input =
                if (item.format == FORMAT_FOLDER) {
                    ComicInput.Folder(uri)
                } else {
                    ComicInput.Archive(uri)
                }
            return runCatching {
                val source = comicSourceFactory.open(input)
                try {
                    source.metadata()
                } finally {
                    source.close()
                }
            }.onFailure { e ->
                Log.w(TAG, "Couldn't read existing metadata for ${item.uri}; writing without it", e)
            }.getOrNull()
        }
    }
