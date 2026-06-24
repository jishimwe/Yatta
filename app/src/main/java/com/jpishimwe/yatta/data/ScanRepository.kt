package com.jpishimwe.yatta.data

import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.jpishimwe.yatta.data.scan.LibraryScanWorker
import com.jpishimwe.yatta.model.ScanState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ScanRepository
    @Inject
    constructor(
        private val workManager: WorkManager,
    ) {
        fun startScan(
            libraryId: Long,
            rootUri: String,
        ) {
            val request =
                OneTimeWorkRequestBuilder<LibraryScanWorker>()
                    .setInputData(
                        workDataOf(
                            LibraryScanWorker.KEY_LIBRARY_ID to libraryId,
                            LibraryScanWorker.KEY_ROOT_URI to rootUri,
                        ),
                    ).build()
            workManager.enqueueUniqueWork(
                uniqueWorkName(libraryId),
                ExistingWorkPolicy.KEEP,
                request,
            )
        }

        fun scanState(libraryId: Long): Flow<ScanState> =
            workManager
                .getWorkInfosForUniqueWorkFlow(uniqueWorkName(libraryId))
                .map { infos ->
                    val info = infos.firstOrNull()
                    when (info?.state) {
                        WorkInfo.State.RUNNING -> {
                            val done = info.progress.getInt(LibraryScanWorker.KEY_DONE, 0)
                            val total = info.progress.getInt(LibraryScanWorker.KEY_TOTAL, 0)
                            ScanState(running = true, done = done, total = total)
                        }
                        WorkInfo.State.FAILED -> {
                            val msg = info.outputData.getString(LibraryScanWorker.KEY_ERROR)
                            ScanState(running = false, error = msg)
                        }
                        WorkInfo.State.SUCCEEDED -> {
                            // Worker may embed a non-fatal notice (e.g. all files unsupported format)
                            val notice = info.outputData.getString(LibraryScanWorker.KEY_ERROR)
                            ScanState(running = false, error = notice)
                        }
                        else -> ScanState(running = false)
                    }
                }

        private fun uniqueWorkName(libraryId: Long) = "library_scan_$libraryId"
    }
