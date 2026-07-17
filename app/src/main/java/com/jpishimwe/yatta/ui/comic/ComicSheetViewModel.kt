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
import com.jpishimwe.yatta.data.scan.SafPermissions
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.model.serializeLockedFields
import com.jpishimwe.yatta.model.toLockedFields
import com.jpishimwe.yatta.reader.ArchiveFormat
import com.jpishimwe.yatta.reader.ComicSourceFactory
import com.jpishimwe.yatta.reader.archiveFormatFromMagic
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.library.toComicInput
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Backs the combined comic sheet (D2) — evolved from the retired `MetadataEditViewModel`, whose
 * load/save logic this ports verbatim (same overlay-preserve rule, same SAF permission gate), plus
 * the actions that used to live in `SeriesDetailViewModel` behind `CoverActionsSheet` — mark
 * read/unread, set-as-series-cover, convert — so the sheet is self-sufficient from just [comicId]
 * (needed for stage 6's reader entry point, which has no `SeriesDetailViewModel` to borrow them from).
 *
 * [LibraryRepository.getComicWithProgressById] stays subscribed for the sheet's lifetime (not a
 * one-shot `.first()`) so a mark-read/unread tap reflects immediately without a dismiss/reopen; the
 * metadata/series-name/convertible-format checks are one-shot IO, loaded once on first arrival, and
 * never repeated by a later `cwp`-only emission (which would otherwise clobber in-progress edits).
 */
@HiltViewModel(assistedFactory = ComicSheetViewModel.Factory::class)
class ComicSheetViewModel
    @AssistedInject
    constructor(
        @Assisted private val comicId: Long,
        private val libraryRepository: LibraryRepository,
        private val comicSourceFactory: ComicSourceFactory,
        private val metadataWriter: MetadataWriter,
        private val scanRepository: ScanRepository,
        private val workManager: WorkManager,
        val paletteCache: CoverPaletteCache,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(comicId: Long): ComicSheetViewModel
        }

        private val _uiState = MutableStateFlow<ComicSheetUiState>(ComicSheetUiState.Loading)
        val uiState: StateFlow<ComicSheetUiState> = _uiState.asStateFlow()

        /**
         * The file's `ComicInfo.xml` as loaded, kept so [save] can carry through the fields
         * [ComicMetadataForm] doesn't model — see [MetadataEditViewModel]'s original doc (ported):
         * a field this form never shows would otherwise be deleted by saving an unrelated one.
         */
        private var loadedMetadata: ComicMetadata? = null

        init {
            viewModelScope.launch {
                libraryRepository.getComicWithProgressById(comicId).collect { cwp ->
                    if (cwp == null) {
                        _uiState.value = ComicSheetUiState.Error
                        return@collect
                    }
                    when (val current = _uiState.value) {
                        is ComicSheetUiState.Loaded -> _uiState.value = current.copy(cwp = cwp)
                        else -> loadDetails(cwp)
                    }
                }
            }
        }

        fun onEvent(event: ComicSheetEvent) {
            when (event) {
                ComicSheetEvent.MarkRead -> markRead()
                ComicSheetEvent.MarkUnread -> markUnread()
                ComicSheetEvent.SetAsSeriesCover -> setAsSeriesCover()
                ComicSheetEvent.Convert -> convert()
                ComicSheetEvent.EnterEdit -> enterEdit()
                ComicSheetEvent.CancelEdit -> cancelEdit()
                ComicSheetEvent.Save -> save()
                is ComicSheetEvent.FieldChanged -> updateField(event.field, event.value)
                is ComicSheetEvent.ReadingDirectionSelected -> selectDirection(event.direction)
                is ComicSheetEvent.ToggleFieldLock -> toggleLock(event.field)
                is ComicSheetEvent.ResetFieldToFetched -> resetFieldToFetched(event.field)
            }
        }

        private suspend fun loadDetails(cwp: ComicWithProgress) {
            val seriesName =
                runCatching {
                    libraryRepository.getSeriesById(cwp.comic.seriesId).first()?.name
                }.getOrNull() ?: cwp.comic.seriesName
            val metadata = loadMetadata(cwp)
            loadedMetadata = metadata
            val isConvertible = withContext(ioDispatcher) { isConvertibleByMagic(cwp) }
            val lockedFields =
                runCatching { libraryRepository.getLockedFields(cwp.comic.id) }
                    .getOrNull()
                    .orEmpty()
                    .toLockedFields()
            val fetchedSeries =
                runCatching { libraryRepository.getFetchedJson(cwp.comic.seriesId) }
                    .getOrNull()
                    ?.let { json ->
                        runCatching {
                            Json.decodeFromString(
                                SeriesMetadata.serializer(),
                                json,
                            )
                        }.getOrNull()
                    }
            _uiState.value =
                ComicSheetUiState.Loaded(
                    cwp = cwp,
                    seriesName = seriesName,
                    metadata = metadata,
                    isConvertible = isConvertible,
                    form = buildForm(cwp.comic, metadata, seriesName),
                    lockedFields = lockedFields,
                    fetchedValues = fetchedFieldValues(fetchedSeries),
                )
        }

        private fun buildForm(
            comic: Comic,
            existing: ComicMetadata?,
            seriesName: String?,
        ): ComicMetadataForm =
            ComicMetadataForm(
                title = existing?.title ?: comic.title.orEmpty(),
                series = existing?.series ?: seriesName ?: comic.seriesName.orEmpty(),
                issueNumber = (existing?.issueNumber ?: comic.issueNumber)?.toString().orEmpty(),
                volume = existing?.volume?.toString().orEmpty(),
                summary = existing?.summary.orEmpty(),
                writer = existing?.writer.orEmpty(),
                penciller = existing?.penciller.orEmpty(),
                genre = existing?.genre.orEmpty(),
                publisher = existing?.publisher.orEmpty(),
                year = existing?.year?.toString().orEmpty(),
                readingDirection = existing?.readingDirection,
            )

        private suspend fun loadMetadata(cwp: ComicWithProgress): ComicMetadata? =
            runCatching {
                withContext(ioDispatcher) {
                    val source = comicSourceFactory.open(cwp.toComicInput())
                    val metadata = source.metadata()
                    source.close()
                    metadata
                }
            }.getOrNull()

        private fun isConvertibleByMagic(cwp: ComicWithProgress): Boolean {
            if (cwp.comic.format !in CONVERTIBLE_FORMATS) return false
            // TAR has no reliable magic bytes — archiveFormatFromMagic never returns Tar. Trust the
            // DB format field instead, mirroring SeriesDetailViewModel.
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

        private fun enterEdit() {
            val state = loaded() ?: return
            _uiState.value =
                state.copy(
                    mode = ComicSheetMode.Edit,
                    formSnapshot = state.form,
                    lockedFieldsSnapshot = state.lockedFields,
                    error = null,
                )
        }

        private fun cancelEdit() {
            val state = loaded() ?: return
            _uiState.value =
                state.copy(
                    mode = ComicSheetMode.View,
                    form = state.formSnapshot ?: state.form,
                    lockedFields = state.lockedFieldsSnapshot ?: state.lockedFields,
                    formSnapshot = null,
                    lockedFieldsSnapshot = null,
                    error = null,
                )
        }

        private fun toggleLock(field: MetadataField) {
            val state = loaded() ?: return
            val locked = state.lockedFields
            _uiState.value =
                state.copy(
                    lockedFields = if (field in locked) locked - field else locked + field,
                )
        }

        private fun updateField(
            field: MetadataField,
            value: String,
        ) {
            val state = loaded() ?: return
            val form =
                when (field) {
                    MetadataField.Title -> state.form.copy(title = value)
                    MetadataField.Series -> state.form.copy(series = value)
                    MetadataField.IssueNumber -> state.form.copy(issueNumber = value)
                    MetadataField.Volume -> state.form.copy(volume = value)
                    MetadataField.Summary -> state.form.copy(summary = value)
                    MetadataField.Writer -> state.form.copy(writer = value)
                    MetadataField.Penciller -> state.form.copy(penciller = value)
                    MetadataField.Genre -> state.form.copy(genre = value)
                    MetadataField.Publisher -> state.form.copy(publisher = value)
                    MetadataField.Year -> state.form.copy(year = value)
                }
            _uiState.value = state.copy(form = form)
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
                // Fail fast on a legacy read-only library grant with an actionable message, rather
                // than a generic "storage failed" the user can only retry into.
                val library =
                    runCatching {
                        libraryRepository.getLibraryForSeries(state.cwp.comic.seriesId)
                    }.getOrNull()
                if (library != null &&
                    !SafPermissions.hasWritePermission(
                        context.contentResolver,
                        Uri.parse(library.rootUri),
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
                val metadata =
                    ComicMetadata(
                        pageCount = 0,
                        title = form.title.ifBlank { null },
                        series = form.series.ifBlank { null },
                        issueNumber = form.issueNumber.toFloatOrNull(),
                        volume = form.volume.toIntOrNull(),
                        summary = form.summary.ifBlank { null },
                        writer = form.writer.ifBlank { null },
                        penciller = form.penciller.ifBlank { null },
                        genre = form.genre.ifBlank { null },
                        publisher = form.publisher.ifBlank { null },
                        year = form.year.toIntOrNull(),
                        readingDirection = form.readingDirection,
                        // Not on this form, so not the user's to clear by saving something else.
                        count = loadedMetadata?.count,
                        web = loadedMetadata?.web,
                        ageRating = loadedMetadata?.ageRating,
                        languageIso = loadedMetadata?.languageIso,
                    )
                val result =
                    metadataWriter.writeMetadata(
                        Uri.parse(state.cwp.comic.fileUri),
                        state.cwp.comic.format,
                        metadata,
                    )
                when (result) {
                    MetadataWriteResult.Success -> {
                        libraryRepository.updateComicAfterMetadataWriteBack(
                            comicId = state.cwp.comic.id,
                            seriesName = form.series.ifBlank { state.cwp.comic.seriesName ?: "" },
                            issueNumber = form.issueNumber.toFloatOrNull(),
                        )
                        libraryRepository.setLockedFields(
                            state.cwp.comic.id,
                            state.lockedFields.serializeLockedFields(),
                        )
                        enqueueRescan(state.cwp.comic.seriesId)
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

        private suspend fun enqueueRescan(seriesId: Long) {
            val library =
                runCatching { libraryRepository.getLibraryForSeries(seriesId) }.getOrNull()
                    ?: return
            // Reuse the single unique "library_scan" work (deduped + visible) rather than stacking
            // an invisible parallel full-library scan on every save.
            scanRepository.startScan(library.id, library.rootUri)
        }

        private companion object {
            val CONVERTIBLE_FORMATS = setOf("CBR", "CB7", "CBT")
        }
    }
