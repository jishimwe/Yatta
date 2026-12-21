package com.jpishimwe.yatta.ui.comic

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkManager
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import com.jpishimwe.yatta.data.scan.ConvertComicWorker
import com.jpishimwe.yatta.domain.comic.ComicDetail
import com.jpishimwe.yatta.domain.comic.ComicDetailLoader
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Backs the combined comic sheet (D2) — evolved from the retired `MetadataEditViewModel`, whose
 * load/save logic this ports verbatim (same overlay-preserve rule, same SAF permission gate), plus
 * the actions that used to live in `SeriesDetailViewModel` behind `CoverActionsSheet` — mark
 * read/unread, set-as-series-cover, convert — so the sheet is self-sufficient from just [comicId]
 * (needed for stage 6's reader entry point, which has no `SeriesDetailViewModel` to borrow them).
 *
 * [ComicDetailLoader.observe] stays subscribed for the sheet's lifetime (not a one-shot `.first()`)
 * so a mark-read/unread tap reflects immediately without a dismiss/reopen; the
 * metadata/series-name/convertible-format/locks/fetched-json loads are one-shot IO, loaded once on
 * first arrival, and never repeated by a later `cwp`-only emission (which would otherwise clobber
 * in-progress edits) — see [ComicDetailLoader]'s own doc for how the tier split makes that hold.
 */
@HiltViewModel(assistedFactory = ComicSheetViewModel.Factory::class)
class ComicSheetViewModel
    @AssistedInject
    constructor(
        @Assisted private val comicId: Long,
        private val libraryRepository: LibraryRepository,
        private val comicDetailLoader: ComicDetailLoader,
        private val metadataWriter: MetadataWriter,
        private val scanRepository: ScanRepository,
        private val workManager: WorkManager,
        val paletteCache: CoverPaletteCache,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(comicId: Long): ComicSheetViewModel
        }

        private val _uiState = MutableStateFlow<ComicSheetUiState>(ComicSheetUiState.Loading)
        val uiState: StateFlow<ComicSheetUiState> = _uiState.asStateFlow()

        /**
         * The file's `ComicInfo.xml` as loaded, kept so [save] can carry through the fields
         * [ComicMetadataForm] doesn't model — a field this form never shows would otherwise be
         * deleted by saving an unrelated one.
         */
        private var loadedMetadata: ComicMetadata? = null

        init {
            viewModelScope.launch {
                comicDetailLoader.observe(comicId).collect { detail ->
                    if (detail == null) {
                        _uiState.value = ComicSheetUiState.Error
                        return@collect
                    }
                    when (val current = _uiState.value) {
                        is ComicSheetUiState.Loaded ->
                            _uiState.value = current.copy(cwp = detail.cwp)
                        else -> loadDetails(detail)
                    }
                }
            }
        }

        fun onEvent(event: ComicSheetEvent) {
            when (event) {
                // Handled by ComicSheetContent before dispatch reaches here — see the event's doc.
                ComicSheetEvent.Read -> {}
                ComicSheetEvent.MatchMetadata -> {}
                ComicSheetEvent.OpenSeries -> {}
                ComicSheetEvent.Retry -> retry()
                ComicSheetEvent.MarkRead -> markRead()
                ComicSheetEvent.MarkUnread -> markUnread()
                ComicSheetEvent.SetAsSeriesCover -> setAsSeriesCover()
                ComicSheetEvent.Convert -> convert()
                ComicSheetEvent.EnterEdit -> loaded()?.let { _uiState.value = it.enteringEdit() }
                ComicSheetEvent.CancelEdit -> loaded()?.let { _uiState.value = it.cancellingEdit() }
                ComicSheetEvent.Save -> save()
                is ComicSheetEvent.FieldChanged -> updateField(event.field, event.value)
                is ComicSheetEvent.ReadingDirectionSelected -> selectDirection(event.direction)
                is ComicSheetEvent.ToggleFieldLock ->
                    loaded()?.let { _uiState.value = it.togglingLock(event.field) }
                is ComicSheetEvent.ResetFieldToFetched -> resetFieldToFetched(event.field)
            }
        }

        private suspend fun loadDetails(detail: ComicDetail) {
            val fileDetail = comicDetailLoader.loadFile(detail.cwp.comic)
            loadedMetadata = fileDetail.metadata
            _uiState.value =
                ComicSheetUiState.Loaded(
                    cwp = detail.cwp,
                    seriesName = detail.seriesName,
                    metadata = fileDetail.metadata,
                    isConvertible = fileDetail.isConvertible,
                    form =
                        buildComicMetadataForm(
                            detail.cwp.comic,
                            fileDetail.metadata,
                            detail.seriesName,
                        ),
                    lockedFields = detail.lockedFields,
                    fetchedValues = detail.fetchedValues,
                )
        }

        /** One-shot re-read of [comicDetailLoader] so Retry gets an immediate Loading beat. */
        private fun retry() {
            _uiState.value = ComicSheetUiState.Loading
            viewModelScope.launch {
                val detail = comicDetailLoader.observe(comicId).first()
                if (detail != null) {
                    loadDetails(detail)
                } else {
                    _uiState.value = ComicSheetUiState.Error
                }
            }
        }

        private fun loaded() = _uiState.value as? ComicSheetUiState.Loaded

        private fun markRead() {
            val cwp = loaded()?.cwp ?: return
            viewModelScope.launch {
                libraryRepository.markComicRead(cwp.comic.comicHash, cwp.comic.pageCount)
            }
        }

        private fun markUnread() {
            val cwp = loaded()?.cwp ?: return
            viewModelScope.launch { libraryRepository.markComicUnread(cwp.comic.comicHash) }
        }

        private fun setAsSeriesCover() {
            val cwp = loaded()?.cwp ?: return
            viewModelScope.launch {
                libraryRepository.setSeriesCover(cwp.comic.seriesId, cwp.comic.id)
            }
        }

        private fun convert() {
            val cwp = loaded()?.cwp ?: return
            ConvertComicWorker.enqueueUnique(workManager, cwp.comic.fileUri)
        }

        private fun updateField(
            field: MetadataField,
            value: String,
        ) {
            val state = loaded() ?: return
            _uiState.value = state.copy(form = state.form.withUpdatedField(field, value))
        }

        private fun selectDirection(direction: ReadingDirection?) {
            val state = loaded() ?: return
            _uiState.value = state.copy(form = state.form.copy(readingDirection = direction))
        }

        private fun resetFieldToFetched(field: MetadataField) {
            val state = loaded() ?: return
            val fetched = state.fetchedValues[field] ?: return
            updateField(field, fetched)
        }

        private fun save() {
            val state = loaded() ?: return
            _uiState.value = state.copy(isSaving = true, error = null)
            viewModelScope.launch {
                if (!hasSeriesLibraryWritePermission(
                        context,
                        libraryRepository,
                        state.cwp.comic.seriesId,
                    )
                ) {
                    _uiState.value =
                        (loaded() ?: state).copy(
                            isSaving = false,
                            error = context.getString(R.string.error_no_write_permission),
                        )
                    return@launch
                }
                val form = state.form
                val metadata = form.toComicMetadata(loadedMetadata)
                val result =
                    metadataWriter.writeMetadata(
                        Uri.parse(state.cwp.comic.fileUri),
                        state.cwp.comic.format,
                        metadata,
                    )
                when (result) {
                    // #61: Success means the archive agrees with Room; SkippedByPreference (#35)
                    // means Room is the only place holding this edit and must outrank a stale file
                    // re-parse next time (see buildComicMetadataForm's resolve()).
                    MetadataWriteResult.Success ->
                        persistFullMetadataAndReturnToView(state, form, metadata, false)
                    MetadataWriteResult.SkippedByPreference ->
                        persistFullMetadataAndReturnToView(state, form, metadata, true)
                    is MetadataWriteResult.UnsupportedFormat ->
                        _uiState.value =
                            (loaded() ?: state).copy(
                                isSaving = false,
                                error = "Unsupported format: ${result.format}",
                            )
                    is MetadataWriteResult.Failed ->
                        _uiState.value =
                            (loaded() ?: state).copy(isSaving = false, error = result.message)
                }
            }
        }

        private suspend fun persistFullMetadataAndReturnToView(
            state: ComicSheetUiState.Loaded,
            form: ComicMetadataForm,
            metadata: ComicMetadata,
            pendingWriteback: Boolean,
        ) {
            persistEditedComicMetadata(
                libraryRepository = libraryRepository,
                scanRepository = scanRepository,
                comic = state.cwp.comic,
                form = form,
                lockedFields = state.lockedFields,
                pendingWriteback = pendingWriteback,
            )
            loadedMetadata = metadata
            _uiState.value =
                (loaded() ?: state).copy(
                    isSaving = false,
                    mode = ComicSheetMode.View,
                    formSnapshot = null,
                    lockedFieldsSnapshot = null,
                    metadata = metadata,
                )
        }
    }
