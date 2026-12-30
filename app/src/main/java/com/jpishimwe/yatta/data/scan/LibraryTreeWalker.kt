package com.jpishimwe.yatta.data.scan

import android.content.Context
import android.net.Uri
import android.util.Log
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import com.jpishimwe.yatta.reader.comicIdFor
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.source.isImageName
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

private const val TAG = "LibraryTreeWalker"

/**
 * [LibraryScanWorker]'s SAF tree walk and per-candidate metadata collection — a plain, testable
 * class split out so `LibraryScanWorker` itself stays orchestration (`doWork`'s four phases) rather
 * than the tree walk and the fast-path heal logic both living inline in the worker. Tree queries
 * go through [SafDocumentSource] so [walkTree] is unit-testable on the JVM without a privileged
 * `DocumentsProvider` (#82).
 */
@Singleton
class LibraryTreeWalker
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val documentSource: SafDocumentSource,
        private val libraryRepository: LibraryRepository,
        private val comicSourceFactory: ComicSourceFactory,
        private val filenameParser: FilenameParser,
        private val comicNameParser: ComicNameParser,
        private val pageExtractionCache: PageExtractionCache,
        private val pageThumbnailStore: PageThumbnailStore,
    ) {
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

        fun rootDocumentId(treeUri: Uri): String = documentSource.rootDocumentId(treeUri)

        suspend fun walkTree(
            treeUri: Uri,
            dirDocId: String,
            dirDisplayName: String?,
            candidates: MutableList<ComicCandidate>,
        ) {
            val children = documentSource.listChildren(treeUri, dirDocId)

            val hasArchive =
                children.any { !it.isDirectory && isArchiveFilename(it.displayName) }
            val hasImages =
                children.any { !it.isDirectory && isImageName(it.displayName) }

            when {
                hasArchive -> {
                    for (child in children) {
                        when {
                            child.isDirectory ->
                                walkTree(treeUri, child.docId, child.displayName, candidates)

                            isArchiveFilename(child.displayName) -> {
                                val docUri = documentSource.childDocumentUri(treeUri, child.docId)
                                candidates.add(
                                    ComicCandidate(
                                        uri = docUri,
                                        displayName = child.displayName,
                                        contentSignature = child.size,
                                        isFolder = false,
                                    ),
                                )
                            }
                        }
                    }
                }

                hasImages -> {
                    val imageCount =
                        children.count { !it.isDirectory && isImageName(it.displayName) }.toLong()
                    val folderUri = documentSource.folderDocumentUri(treeUri, dirDocId)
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
                    for (child in children.filter { it.isDirectory }) {
                        walkTree(treeUri, child.docId, child.displayName, candidates)
                    }
                }
            }
        }

        private fun resolveFormat(candidate: ComicCandidate): String =
            resolveComicFormat(context, candidate)
    }
