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
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import com.jpishimwe.yatta.reader.comicIdFor
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.source.isImageName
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
private val ARCHIVE_EXTENSIONS = setOf("cbz", "cbr", "cb7", "cbt", "zip", "pdf")

@HiltWorker
class LibraryScanWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val libraryRepository: LibraryRepository,
        private val comicSourceFactory: ComicSourceFactory,
        private val coverExtractor: CoverThumbnailExtractor,
        private val filenameParser: FilenameParser,
        private val comicNameParser: ComicNameParser,
        private val pageExtractionCache: PageExtractionCache,
        private val pageThumbnailStore: PageThumbnailStore,
        @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : CoroutineWorker(context, params) {
        companion object {
            const val KEY_LIBRARY_ID = "library_id"
            const val KEY_ROOT_URI = "root_uri"
            const val KEY_DONE = "done"
            const val KEY_TOTAL = "total"
            const val KEY_ERROR = "error"
        }

        // `internal` (not `private`) for the same reason as `collectMetadata` below — it's the
        // return type the heal test asserts against.
        internal data class ScannedComic(
            val candidate: ComicCandidate,
            val comicHash: String,
            val pageCount: Int,
            val title: String?,
            val seriesName: String,
            val issueNumber: Float?,
            val format: String,
            val numberKind: String? = null,
            val year: Int? = null,
            val edition: String? = null,
        )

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
                    walkTree(applicationContext, rootUri, rootDocId, null, candidates)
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
                val scanned = mutableListOf<ScannedComic>()
                for (candidate in candidates) {
                    val info = collectMetadata(candidate) { skippedUnsupported++ }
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
                val comicsBySeriesId = mutableMapOf<Long, MutableList<Pair<Long, ScannedComic>>>()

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

        // `internal` (not `private`) solely so the fast-path heal test below can call it directly —
        // `doWork()` can't be driven in a test because `walkTree()` needs a real SAF DocumentsProvider
        // (see the test-layer design doc's "Known gaps"), so this is the only reachable seam.
        internal suspend fun collectMetadata(
            candidate: ComicCandidate,
            onUnsupported: () -> Unit = {},
        ): ScannedComic? {
            val uri = candidate.uri
            val displayName = candidate.displayName
            val input = if (candidate.isFolder) ComicInput.Folder(uri) else ComicInput.Archive(uri)

            // Check if existing scan data is still valid (content unchanged)
            val existing = libraryRepository.getComicByUri(uri.toString())
            val storedSignature =
                existing?.let {
                    libraryRepository.getContentSignatureFor(
                        uri.toString(),
                    )
                }
            if (existing != null &&
                existing.pageCount > 0 &&
                storedSignature == candidate.contentSignature
            ) {
                // Reuse stored series name to preserve it in grouping
                val sName =
                    existing.seriesName?.takeIf { it.isNotBlank() }
                        ?: filenameParser.parse(displayName).first
                // Rows scanned before `number_kind` existed were migrated in with it null, and this
                // fast path used to carry that null forward verbatim — so no amount of rescanning
                // ever populated it, and a library scanned before the column landed stayed 100 %
                // null (observed on device: 329 of 329). Re-derive it from the filename when it's
                // missing: the parse is pure string work, so it costs the fast path nothing, and it
                // un-breaks everything that routes on the kind (the hero's numeral, VolumeMatcher's
                // volume-vs-chapter buckets, ComicNameFormatter's digit padding). Only backfilled
                // when absent — a kind already stored may have come from richer evidence than the
                // filename. `year`/`edition` share the same migration gap and are healed the same
                // way below; `MediumDetector`'s Volume rule no longer guards on `year` being null,
                // so backfilling it here cannot reclassify a volume-numbered release out of Manga.
                // (`year` still decides the Issue rule — but that one only ever adds Comic, which
                // is unreachable while the value is null, so healing it can only improve matters.)
                val healedParsedName = comicNameParser.parse(displayName)
                val healedNumberKind = existing.numberKind?.name ?: healedParsedName.numberKind.name
                // Re-derive from magic bytes (not `existing.format`) so a row mislabelled before this
                // fix self-heals on the next rescan — its content signature is unchanged, but an 8-byte
                // re-read is cheap and the true container may differ from what was stored.
                return ScannedComic(
                    candidate = candidate,
                    comicHash = existing.comicHash,
                    pageCount = existing.pageCount,
                    title = existing.title,
                    seriesName = sName,
                    issueNumber = existing.issueNumber,
                    format = resolveFormat(candidate),
                    numberKind = healedNumberKind,
                    year = existing.year ?: healedParsedName.year,
                    edition = existing.edition ?: healedParsedName.edition,
                )
            }

            // Known comic, but its file changed at this location (same URI, different content
            // signature): the extracted pages and thumbnails cached under its unchanged comicHash
            // are now stale. Evict both before re-extracting below. Not run for a brand-new comic
            // (`existing == null`, nothing cached yet) or merely for `pageCount == 0`.
            if (existing != null && storedSignature != candidate.contentSignature) {
                pageExtractionCache.evictComic(existing.comicHash)
                pageThumbnailStore.evictComic(existing.comicHash)
            }

            val source =
                runCatching { comicSourceFactory.open(input) }
                    .getOrElse { e ->
                        if (e is UnsupportedComicFormatException) {
                            Log.d(TAG, "Skipping unsupported format: ${candidate.displayName}")
                            onUnsupported()
                        } else {
                            Log.w(TAG, "Cannot open ${candidate.displayName}", e)
                        }
                        return null
                    }

            val metadata: ComicMetadata? = runCatching { source.metadata() }.getOrNull()
            runCatching { source.close() }

            val parsedName = comicNameParser.parse(displayName)
            val seriesName = metadata?.series?.takeIf { it.isNotBlank() } ?: parsedName.series
            val issueNumber = metadata?.issueNumber ?: parsedName.number

            return ScannedComic(
                candidate = candidate,
                comicHash = comicIdFor(uri),
                pageCount = source.pageCount,
                title = metadata?.title,
                seriesName = seriesName,
                issueNumber = issueNumber,
                format = resolveFormat(candidate),
                numberKind = parsedName.numberKind.name,
                year = parsedName.year,
                edition = parsedName.edition,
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

        private suspend fun walkTree(
            context: Context,
            treeUri: Uri,
            dirDocId: String,
            dirDisplayName: String?,
            candidates: MutableList<ComicCandidate>,
        ) {
            val childrenUri =
                DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, dirDocId)
            val projection =
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                )

            data class Child(
                val docId: String,
                val name: String,
                val mime: String,
                val size: Long,
            )

            Log.d(TAG, "walkTree: querying $childrenUri")
            val children = mutableListOf<Child>()
            val cursor =
                context.contentResolver.query(childrenUri, projection, null, null, null)
            Log.d(
                TAG,
                "walkTree: cursor=${cursor?.let {
                    "${it.count} rows, cols=${it.columnNames.toList()}"
                } ?: "null"}",
            )
            cursor?.use {
                val idCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol =
                    it.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (idCol < 0 || nameCol < 0 || mimeCol < 0) {
                    Log.w(
                        TAG,
                        "walkTree: missing required columns idCol=$idCol nameCol=$nameCol mimeCol=$mimeCol",
                    )
                    return
                }
                while (it.moveToNext()) {
                    val name = it.getString(nameCol) ?: continue
                    val docId = it.getString(idCol) ?: continue
                    val mime = it.getString(mimeCol) ?: ""
                    val size =
                        if (sizeCol >= 0 && !it.isNull(sizeCol)) it.getLong(sizeCol) else 0L
                    Log.d(TAG, "walkTree: child name=$name mime=$mime size=$size")
                    children.add(Child(docId, name, mime, size))
                }
            }

            val hasArchive =
                children.any {
                    it.mime != DocumentsContract.Document.MIME_TYPE_DIR &&
                        isArchiveFilename(it.name)
                }
            val hasImages =
                children.any {
                    it.mime != DocumentsContract.Document.MIME_TYPE_DIR && isImageName(it.name)
                }

            when {
                hasArchive -> {
                    for (child in children) {
                        when {
                            child.mime == DocumentsContract.Document.MIME_TYPE_DIR ->
                                walkTree(context, treeUri, child.docId, child.name, candidates)

                            isArchiveFilename(child.name) -> {
                                val docUri =
                                    DocumentsContract.buildDocumentUriUsingTree(
                                        treeUri,
                                        child.docId,
                                    )
                                candidates.add(
                                    ComicCandidate(
                                        uri = docUri,
                                        displayName = child.name,
                                        contentSignature = child.size,
                                        isFolder = false,
                                    ),
                                )
                            }
                        }
                    }
                }

                hasImages -> {
                    val imageCount = children.count { isImageName(it.name) }.toLong()
                    val folderUri =
                        DocumentsContract.buildTreeDocumentUri(treeUri.authority!!, dirDocId)
                    candidates.add(
                        ComicCandidate(
                            uri = folderUri,
                            displayName =
                                dirDisplayName
                                    ?: dirDocId.substringAfterLast('/'),
                            contentSignature = imageCount,
                            isFolder = true,
                        ),
                    )
                }

                else -> {
                    for (child in children.filter {
                        it.mime == DocumentsContract.Document.MIME_TYPE_DIR
                    }) {
                        walkTree(context, treeUri, child.docId, child.name, candidates)
                    }
                }
            }
        }

        private fun isArchiveFilename(name: String): Boolean =
            name.substringAfterLast('.', "").lowercase() in ARCHIVE_EXTENSIONS

        /**
         * The true `Comic.format` for [candidate]: magic-byte sniff for archives (a `.cbz` is often
         * really a RAR/7z scanlation repack), extension as fallback (also the sole source for TAR,
         * which has no reliable leading magic). Folders always map to `"FOLDER"`.
         */
        private fun resolveFormat(candidate: ComicCandidate): String {
            if (candidate.isFolder) return formatOf(candidate.displayName, isFolder = true)
            return sniffArchiveFormat(applicationContext, candidate.uri)
                ?: formatOf(candidate.displayName, isFolder = false)
        }

        private fun formatOf(
            name: String,
            isFolder: Boolean,
        ): String =
            if (isFolder) {
                "FOLDER"
            } else {
                when (name.substringAfterLast('.', "").lowercase()) {
                    "pdf" -> "PDF"
                    "cbz", "zip" -> "CBZ"
                    "cbr" -> "CBR"
                    "cb7" -> "CB7"
                    "cbt", "tar" -> "CBT"
                    else -> "UNKNOWN"
                }
            }
    }

data class ComicCandidate(
    val uri: Uri,
    val displayName: String,
    val contentSignature: Long,
    val isFolder: Boolean,
)
