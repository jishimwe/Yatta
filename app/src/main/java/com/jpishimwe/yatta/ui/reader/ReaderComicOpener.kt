package com.jpishimwe.yatta.ui.reader

import android.util.Log
import androidx.annotation.StringRes
import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.ComicSettings
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.scan.VolumeAvailability
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.ComicSource
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.reader.comicIdFor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * [ReaderViewModel]'s session-open and background-inspection collaborator — opens a [ComicSource],
 * resolves persisted settings / library record / initial [ReaderUiState.Loaded], inspects page
 * dimensions for spread layout and webtoon inference, and performs the final `onCleared` flush.
 * Plain class constructed inside the VM (not `@Inject`ed); the VM stays the sole writer of
 * `_uiState` and `_spreadLayout`.
 */
internal class ReaderComicOpener(
    private val sourceFactory: ComicSourceFactory,
    private val settingsStore: ComicSettingsStore,
    private val appSettingsStore: AppSettingsStore,
    private val filterSettingsStore: FilterSettingsStore,
    private val libraryRepository: LibraryRepository,
    private val volumeAvailability: VolumeAvailability,
    private val ioDispatcher: CoroutineDispatcher,
) {
    sealed interface OpenSessionResult {
        data class Opened(
            val source: ComicSource,
            val comicId: String,
            val comic: Comic?,
            val initialState: ReaderUiState.Loaded,
            val directionOrigin: DirectionOrigin,
            val hadSavedSettings: Boolean,
        ) : OpenSessionResult

        data class Failed(
            @param:StringRes val messageRes: Int,
        ) : OpenSessionResult
    }

    data class MetadataResolution(
        val applyDirection: Boolean,
        val updatedState: (ReaderUiState.Loaded) -> ReaderUiState.Loaded,
    )

    suspend fun openSession(
        input: ComicInput,
        startPage: Int?,
    ): OpenSessionResult {
        val opened =
            runCatching { sourceFactory.open(input) }
                .getOrElse { error ->
                    Log.w(TAG, "Failed to open comic: $input", error)
                    return OpenSessionResult.Failed(
                        readerErrorMessageFor(error, input, volumeAvailability),
                    )
                }
        val comicId = comicIdFor(input.uri)

        val saved = settingsStore.load(comicId)
        val initialPage = startPage ?: saved?.page ?: 0
        val filterSpec = filterSettingsStore.load(comicId)

        // Hoisted once so both the series-direction lookup (D1 rung 2) and resolveNeighbours
        // share it instead of each doing their own getComicByUri round-trip. A miss (comic
        // not yet scanned, or the lookup failing) must not break opening the comic.
        val comic =
            runCatching { libraryRepository.getComicByUri(input.uri.toString()) }
                .getOrNull()
        val seriesDirection =
            comic?.let {
                runCatching { libraryRepository.getSeriesDirection(it.seriesId) }
                    .getOrNull()
            }
        // Hoisted once, same idiom as `comic` above — the direction chain's rung 4 and the
        // reading-mode fallback below both read it, so this covers both with one DataStore
        // read instead of two.
        val appSettings = appSettingsStore.settings.first()
        val resolved =
            resolveReadingDirection(
                // Only an explicit user pick pins the direction (persisted as
                // directionPinned). A direction that merely rode along with saved page
                // progress — or the placeholder markComicRead() fabricates — is not an
                // input to the chain; see resolveReadingDirection's KDoc.
                pinned = saved?.direction?.takeIf { saved.directionPinned },
                series = seriesDirection,
                // ComicInfo.xml's direction is applied later, off loadMetadataSummary, so it
                // never delays the first page paint (D3).
                source = null,
                appDefault = appSettings.defaultReadingDirection,
            )

        val initialState =
            ReaderUiState.Loaded(
                pageCount = opened.pageCount,
                currentPage = initialPage,
                // A never-before-opened comic (no saved ComicSettings row) falls back to the
                // app-wide default (#36) instead of a hardcoded Single.
                readingMode = saved?.readingMode ?: appSettings.defaultReadingMode,
                // Only an explicit mode pick pins the mode (persisted as readingModePinned).
                // A mode that merely rode along with saved page progress stays unpinned, so
                // the window-width spread⇄single default still applies (Pillar A / D2a).
                readingModeUserPinned = saved?.readingModePinned ?: false,
                direction = resolved.direction,
                fitMode = saved?.fitMode ?: FitMode.Screen,
                // Sticky latch seeded from the persisted row (see Loaded.completed's KDoc) —
                // never re-derived from currentPage here or anywhere else.
                completed = saved?.completed ?: false,
                comicKey = comicId,
                filterSpec = filterSpec,
            )

        return OpenSessionResult.Opened(
            source = opened,
            comicId = comicId,
            comic = comic,
            initialState = initialState,
            directionOrigin = resolved.origin,
            hadSavedSettings = saved != null,
        )
    }

    suspend fun computeWidePages(src: ComicSource): List<SpreadSlot> {
        val wide =
            (0 until src.pageCount).map { i ->
                runCatching { src.pageDimensions(i) }.getOrNull()?.isWideSpread()
            }
        return buildSpreadLayout(wide)
    }

    suspend fun shouldInferWebtoon(src: ComicSource): Boolean {
        val pagesToCheck = minOf(WEBTOON_CHECK_PAGES, src.pageCount)
        var tallCount = 0
        var checkedCount = 0
        for (i in 0 until pagesToCheck) {
            val result = src.openPage(i)
            if (result is PageResult.Image) {
                val size = result.page.intrinsicSize ?: continue
                checkedCount++
                if (size.height > size.width * WEBTOON_RATIO) tallCount++
            }
        }
        return checkedCount > 0 && tallCount > checkedCount / 2
    }

    /**
     * Best-effort writer/year for `PageActionsSheet`'s identity header — fetched off the main
     * thread and applied after [ReaderUiState.Loaded] is first published, so parsing
     * `ComicInfo.xml` never delays the first page paint. Also carries rung 3 of
     * [resolveReadingDirection] (D1/D3) when `directionOrigin` is still
     * [DirectionOrigin.AppDefault].
     *
     * Decides `applyDirection` *before* returning the state transform, and drops the whole late
     * update if [comicId] no longer matches (D5) — `StateFlow.update` re-evaluates its lambda on a
     * lost CAS, so mutating `directionOrigin` inside the lambda would make it non-idempotent.
     */
    suspend fun resolveMetadataSummary(
        src: ComicSource,
        comicId: String,
        currentState: () -> ReaderUiState,
        currentOrigin: () -> DirectionOrigin,
    ): MetadataResolution? {
        val meta = runCatching { src.metadata() }.getOrNull() ?: return null
        val current = currentState()
        if (current !is ReaderUiState.Loaded || current.comicKey != comicId) return null
        val sourceDirection = meta.readingDirection
        val applyDirection =
            sourceDirection != null && currentOrigin() == DirectionOrigin.AppDefault
        return MetadataResolution(
            applyDirection = applyDirection,
            updatedState = { state ->
                state.copy(
                    writer = meta.writer,
                    year = meta.year,
                    direction = if (applyDirection) sourceDirection else state.direction,
                )
            },
        )
    }

    fun flushAndClose(
        toClose: ComicSource?,
        finalComicId: String?,
        finalState: ReaderUiState.Loaded?,
        finalDirectionPinned: Boolean,
    ) {
        CoroutineScope(ioDispatcher).launch(NonCancellable) {
            if (finalState != null && finalComicId != null) {
                runCatching {
                    settingsStore.save(
                        finalComicId,
                        ComicSettings(
                            page = finalState.currentPage,
                            readingMode = finalState.readingMode,
                            direction = finalState.direction,
                            fitMode = finalState.fitMode,
                            // Same latched OR as persistSettings() — see its comment.
                            completed =
                                finalState.completed ||
                                    finalState.currentPage >= finalState.pageCount - 1,
                            readingModePinned = finalState.readingModeUserPinned,
                            // Same anti-pollution invariant as persistSettings() — see its comment.
                            directionPinned = finalDirectionPinned,
                        ),
                    )
                }
            }
            toClose?.close()
        }
    }

    private companion object {
        const val TAG = "ReaderViewModel"
        const val WEBTOON_CHECK_PAGES = 3
        const val WEBTOON_RATIO = 2.5f
    }
}

internal inline fun ReaderUiState.mapLoaded(
    comicKey: String? = null,
    transform: (ReaderUiState.Loaded) -> ReaderUiState.Loaded,
): ReaderUiState =
    if (this is ReaderUiState.Loaded && (comicKey == null || this.comicKey == comicKey)) {
        transform(this)
    } else {
        this
    }

internal fun ReaderUiState.Loaded.withNeighbours(
    res: VolumeNavigator.NeighbourResolution,
): ReaderUiState.Loaded =
    copy(
        previous = res.previous,
        next = res.next,
        seriesVolumeLabel = res.seriesVolumeLabel,
        comicId = res.comicId,
    )

/**
 * Returns the updated [ReaderUiState.Loaded] for a reported page [index], or `null` when a
 * genuinely no-op page report must not write state, prefetch, or persist — every reading-mode flip
 * destroys one pager and builds the other, and the fresh pager's `settledPage` collector emits on
 * collection start, reporting the page the reader was already on (#44). The `completed` clause is
 * load-bearing: a same-page report still goes through when it first sets `completed` on the last
 * page; once true, `completed` latches upward only and never flips back to false from a page turn.
 */
internal fun ReaderUiState.Loaded.withPageTurn(index: Int): ReaderUiState.Loaded? {
    if (currentPage == index && (completed || index < pageCount - 1)) return null
    return copy(
        currentPage = index,
        completed = completed || index >= pageCount - 1,
    )
}
