package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.metadata.TextNormalizer
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSourceFactory
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val TAG = "LibraryScanWorker"
private const val COVER_CONCURRENCY = 4

@HiltWorker
class LibraryScanWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val libraryRepository: LibraryRepository,
        private val comicSourceFactory: ComicSourceFactory,
        private val coverExtractor: CoverThumbnailExtractor,
        private val treeWalker: LibraryTreeWalker,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : CoroutineWorker(context, params) {
        companion object {
            const val KEY_LIBRARY_ID = "library_id"
            const val KEY_ROOT_URI = "root_uri"
            const val KEY_DONE = "done"
            const val KEY_TOTAL = "total"
            const val KEY_ERROR = "error"
        }

        // Delegates to `treeWalker` — kept as a thin passthrough (not just called inline from
        // `doWork` below) so `LibraryScanWorkerTest`'s fast-path heal tests, which drive this via
        // `TestListenableWorkerBuilder` and call it directly, need no changes (B1, #69).
        internal suspend fun collectMetadata(
            candidate: ComicCandidate,
            onUnsupported: () -> Unit = {},
        ): LibraryTreeWalker.ScannedComic? = treeWalker.collectMetadata(candidate, onUnsupported)

        override suspend fun doWork(): Result =
            withContext(ioDispatcher) {
                val libraryId = inputData.getLong(KEY_LIBRARY_ID, -1L)
                val rootUriStr =
                    inputData.getString(KEY_ROOT_URI)
                        ?: return@withContext Result.failure(
                            workDataOf(
                                KEY_ERROR to
                                    applicationContext.getString(R.string.error_missing_root_uri),
                            ),
                        )
                if (libraryId == -1L) {
                    return@withContext Result.failure(
                        workDataOf(
                            KEY_ERROR to
                                applicationContext.getString(R.string.error_missing_library_id),
                        ),
                    )
                }

                val rootUri = Uri.parse(rootUriStr)
                Log.d(TAG, "doWork: rootUri=$rootUri")

                // ── Phase 1: enumerate the tree ──────────────────────────────────────
                val candidates = mutableListOf<ComicCandidate>()
                runCatching {
                    val rootDocId = DocumentsContract.getTreeDocumentId(rootUri)
                    Log.d(TAG, "doWork: rootDocId=$rootDocId")
                    treeWalker.walkTree(rootUri, rootDocId, null, candidates)
                }.onFailure { e ->
                    Log.e(TAG, "Tree walk failed for $rootUriStr", e)
                    return@withContext Result.failure(workDataOf(KEY_ERROR to e.message))
                }

                val total = candidates.size
                Log.d(TAG, "doWork: found $total candidates")
                var done = 0
                var skippedUnsupported = 0
                setProgress(workDataOf(KEY_DONE to 0, KEY_TOTAL to total))

                // ── Phase 2: open each source and collect metadata ────────────────────
                val scanned = mutableListOf<LibraryTreeWalker.ScannedComic>()
                for (candidate in candidates) {
                    val info = treeWalker.collectMetadata(candidate) { skippedUnsupported++ }
                    if (info != null) scanned.add(info)
                    done++
                    setProgress(workDataOf(KEY_DONE to done, KEY_TOTAL to total))
                }
                Log.d(
                    TAG,
                    "doWork: Phase 2 produced ${scanned.size} scanned comics (skipped $skippedUnsupported unsupported)",
                )

                // ── Phase 3: group → upsert series → upsert comics ───────────────────
                // Key: folded series name
                val groups = scanned.groupBy { TextNormalizer.fold(it.seriesName) }
                // (seriesId → list of (comicId, ScannedComic)) for cover extraction
                val comicsBySeriesId =
                    mutableMapOf<Long, MutableList<Pair<Long, LibraryTreeWalker.ScannedComic>>>()

                for ((_, infos) in groups) {
                    val displayName = infos.first().seriesName
                    val seriesId =
                        runCatching {
                            libraryRepository.upsertSeries(libraryId, displayName, null)
                        }.getOrElse { e ->
                            Log.w(TAG, "Failed to upsert series $displayName", e)
                            continue
                        }

                    val pairs = comicsBySeriesId.getOrPut(seriesId) { mutableListOf() }
                    // Sort by issue number (nulls last) for deterministic cover selection
                    for (info in infos.sortedWith(compareBy(nullsLast()) { it.issueNumber })) {
                        val comicId =
                            runCatching {
                                libraryRepository.upsertComic(
                                    seriesId = seriesId,
                                    fileUri = info.candidate.uri.toString(),
                                    comicHash = info.comicHash,
                                    format = info.format,
                                    pageCount = info.pageCount,
                                    title = info.title,
                                    seriesName = info.seriesName,
                                    issueNumber = info.issueNumber,
                                    contentSignature = info.candidate.contentSignature,
                                    numberKind = info.numberKind,
                                    year = info.year,
                                    edition = info.edition,
                                )
                            }.getOrElse { e ->
                                Log.w(
                                    TAG,
                                    "Failed to upsert comic ${info.candidate.displayName}",
                                    e,
                                )
                                continue
                            }
                        pairs.add(comicId to info)
                    }

                    // Cover = first (lowest issue number) comic
                    pairs.firstOrNull()?.let { (comicId, _) ->
                        runCatching { libraryRepository.setSeriesCover(seriesId, comicId) }
                    }
                }

                // ── Phase 4: extract covers (bounded concurrency) ─────────────────────
                val coverSemaphore = Semaphore(COVER_CONCURRENCY)
                coroutineScope {
                    for ((_, pairs) in comicsBySeriesId) {
                        for ((comicId, info) in pairs) {
                            launch {
                                coverSemaphore.withPermit {
                                    extractCoverFor(info.candidate, info.comicHash, comicId)
                                }
                            }
                        }
                    }
                }

                Log.d(
                    TAG,
                    "doWork: Phase 3 wrote ${comicsBySeriesId.values.sumOf {
                        it.size
                    }} comics across ${comicsBySeriesId.size} series",
                )

                val successMsg =
                    if (scanned.isEmpty() && skippedUnsupported > 0) {
                        "Found $skippedUnsupported file(s) but all are unsupported format (CBR/CB7/CBT). Only CBZ, PDF, and image folders are supported."
                    } else {
                        null
                    }
                Result.success(
                    if (successMsg != null) workDataOf(KEY_ERROR to successMsg) else workDataOf(),
                )
            }

        private suspend fun extractCoverFor(
            candidate: ComicCandidate,
            comicHash: String,
            comicId: Long,
        ) {
            val input =
                if (candidate.isFolder) {
                    ComicInput.Folder(candidate.uri)
                } else {
                    ComicInput.Archive(candidate.uri)
                }
            val thumbFile = coverExtractor.thumbFileFor(comicHash)
            if (thumbFile.exists()) return // already extracted on a previous scan

            val source = runCatching { comicSourceFactory.open(input) }.getOrNull() ?: return
            runCatching {
                val ok = coverExtractor.extractTo(source, comicHash, thumbFile)
                if (ok) libraryRepository.updateCoverThumb(comicId, thumbFile.absolutePath)
            }
            runCatching { source.close() }
        }
    }
