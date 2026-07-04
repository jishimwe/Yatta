package com.jpishimwe.yatta.ui.library

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.MetadataWriteRepository
import com.jpishimwe.yatta.data.scan.ConvertComicWorker
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataWriteState
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.reader.ArchiveFormat
import com.jpishimwe.yatta.reader.archiveFormatFromMagic
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SeriesDetailUiState {
    data object Loading : SeriesDetailUiState

    data class Loaded(
        val series: Series?,
        val comics: List<ComicWithProgress>,
        /** Comic IDs whose on-disk format is RAR4 / CB7 / CBT — not yet converted to ZIP. */
        val convertibleComicIds: Set<Long> = emptySet(),
        /** Non-null only while a metadata write-back is running or has just failed. */
        val writeState: MetadataWriteState? = null,
    ) : SeriesDetailUiState
}

@HiltViewModel
class SeriesDetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val libraryRepository: LibraryRepository,
        private val workManager: WorkManager,
        private val metadataWriteRepository: MetadataWriteRepository,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
        val paletteCache: CoverPaletteCache,
    ) : ViewModel() {
        private val seriesId: Long = checkNotNull(savedStateHandle["seriesId"])

        /**
         * For each CBR/CB7/CBT comic, reads 8 magic bytes to confirm the file is still in its
         * original format (not already a ZIP after a prior conversion). Runs on [ioDispatcher]
         * via [flowOn] so ContentResolver IO never reaches the main thread.
         */
        private val convertibleComicIds: Flow<Set<Long>> =
            libraryRepository
                .getComicsForSeries(seriesId)
                .map { comics ->
                    val candidates = comics.filter { it.comic.format in CONVERTIBLE_FORMATS }
                    coroutineScope {
                        candidates
                            .map { async { if (isConvertibleByMagic(it)) it.comic.id else null } }
                            .map { it.await() }
                            .filterNotNull()
                            .toSet()
                    }
                }.flowOn(ioDispatcher)

        val uiState: StateFlow<SeriesDetailUiState> =
            combine(
                libraryRepository.getSeriesById(seriesId),
                libraryRepository.getComicsForSeries(seriesId),
                convertibleComicIds,
                metadataWriteRepository.writeState(seriesId),
            ) { series, comics, convertible, writeState ->
                SeriesDetailUiState.Loaded(
                    series = series,
                    comics = comics,
                    convertibleComicIds = convertible,
                    writeState =
                        writeState.takeIf { it.running || it.error != null || it.failed > 0 },
                )
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5_000),
                initialValue = SeriesDetailUiState.Loading,
            )

        /**
         * Enqueues a [ConvertComicWorker] for [cwp]. WorkManager deduplicates by URI so tapping
         * twice is safe (KEEP policy). The worker re-scans after success, refreshing the library.
         */
        fun startConvert(cwp: ComicWithProgress) {
            ConvertComicWorker.enqueueUnique(workManager, cwp.comic.fileUri)
        }

        fun markComicRead(cwp: ComicWithProgress) {
            viewModelScope.launch {
                libraryRepository.markComicRead(cwp.comic.comicHash, cwp.comic.pageCount)
            }
        }

        fun markComicUnread(cwp: ComicWithProgress) {
            viewModelScope.launch { libraryRepository.markComicUnread(cwp.comic.comicHash) }
        }

        fun setAsSeriesCover(cwp: ComicWithProgress) {
            viewModelScope.launch { libraryRepository.setSeriesCover(seriesId, cwp.comic.id) }
        }

        private suspend fun isConvertibleByMagic(cwp: ComicWithProgress): Boolean {
            // TAR has no reliable magic bytes — archiveFormatFromMagic never returns Tar.
            // Trust the DB format field instead.
            if (cwp.comic.format == "CBT") return true
            val uri = Uri.parse(cwp.comic.fileUri)
            val magic =
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readNBytes(8) }
                }.getOrNull() ?: return false
            return when (archiveFormatFromMagic(magic)) {
                ArchiveFormat.Rar, ArchiveFormat.SevenZip -> true
                else -> false
            }
        }

        private companion object {
            val CONVERTIBLE_FORMATS = setOf("CBR", "CB7", "CBT")
        }
    }
