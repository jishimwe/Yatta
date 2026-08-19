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
import com.jpishimwe.yatta.domain.comic.ComicDetail
import com.jpishimwe.yatta.domain.comic.ComicDetailLoader
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.serializeLockedFields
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
 * (needed for stage 6's reader entry point, which has no `SeriesDetailViewModel` to borrow them from).
 *
 * [ComicDetailLoader.observe] stays subscribed for the sheet's lifetime (not a one-shot `.first()`)
 * so a mark-read/unread tap reflects immediately without a dismiss/reopen; the
 * metadata/series-name/convertible-format/locks/fetched-json loads are one-shot IO, loaded once on
 * first arrival, and never repeated by a later `cwp`-only emission (which would otherwise clobber
 * in-progress edits) — see [ComicDetailLoader]'s own doc for how the tier split makes that guarantee.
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
         * [ComicMetadataForm] doesn't model — see [MetadataEditViewModel]'s original doc (ported):
         * a field this form never shows would otherwise be deleted by saving an unrelated one.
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
                            _uiState.value =
                                current.copy(cwp = detail.cwp)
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
                ComicSheetEvent.EnterEdit -> enterEdit()
                ComicSheetEvent.CancelEdit -> cancelEdit()
                ComicSheetEvent.Save -> save()
                is ComicSheetEvent.FieldChanged -> updateField(event.field, event.value)
                is ComicSheetEvent.ReadingDirectionSelected -> selectDirection(event.direction)
                is ComicSheetEvent.ToggleFieldLock -> toggleLock(event.field)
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
                    form = buildForm(detail.cwp.comic, fileDetail.metadata, detail.seriesName),
                    lockedFields = detail.lockedFields,
                    fetchedValues = detail.fetchedValues,
                )
        }

        /** File-vs-Room merge for one field (#61). Normally the freshly parsed file value wins and
         * Room only fills a gap — respects an edit made outside Yatta. When [roomFirst] (this
         * comic's last save had its archive write withheld), Room is authoritative **outright**,
         * `null` included — [updateFullMetadata]'s pending write always captures the complete form,
         * so a `null` there means the user genuinely cleared the field, not "nothing known." Falling
         * back to `fileValue` in that case would silently restore the stale, never-touched value. */
        private fun <T> resolve(
            fileValue: T?,
            roomValue: T?,
            roomFirst: Boolean,
        ): T? = if (roomFirst) roomValue else fileValue ?: roomValue

        private fun buildForm(
            comic: Comic,
            existing: ComicMetadata?,
            seriesName: String?,
        ): ComicMetadataForm {
            val roomFirst = comic.metadataPendingWriteback
            // `series` keeps its extra middle tier (the `series` table's own canonical name) between
            // the file value and the Room fallback — on whichever side `roomFirst` puts `comic.seriesName`.
            val series =
                if (roomFirst) {
                    comic.seriesName?.takeIf { it.isNotBlank() } ?: existing?.series
                        ?: seriesName.orEmpty()
                } else {
                    existing?.series ?: seriesName ?: comic.seriesName.orEmpty()
                }
            return ComicMetadataForm(
                title = resolve(existing?.title, comic.title, roomFirst).orEmpty(),
                series = series,
                issueNumber =
                    resolve(
                        existing?.issueNumber,
                        comic.issueNumber,
                        roomFirst,
                    )?.toString().orEmpty(),
                volume = resolve(existing?.volume, comic.volume, roomFirst)?.toString().orEmpty(),
                summary = resolve(existing?.summary, comic.summary, roomFirst).orEmpty(),
                writer = resolve(existing?.writer, comic.writer, roomFirst).orEmpty(),
                penciller = resolve(existing?.penciller, comic.penciller, roomFirst).orEmpty(),
                genre = resolve(existing?.genre, comic.genre, roomFirst).orEmpty(),
                publisher = resolve(existing?.publisher, comic.publisher, roomFirst).orEmpty(),
                // Room-side fallback is `metadataYear`, not `year` — `year` is `ComicNameParser`-derived
                // from the filename (hero numeral, VolumeMatcher) and means something else entirely.
                year = resolve(existing?.year, comic.metadataYear, roomFirst)?.toString().orEmpty(),
                readingDirection =
                    resolve(existing?.readingDirection, comic.metadataReadingDirection, roomFirst),
            )
        }

        /** A one-shot re-read of [comicDetailLoader], for [ComicSheetEvent.Retry]. The live
         * subscription in [init] already recovers automatically the moment Room emits a non-null
         * row again; this exists so a Retry tap gets its own immediate Loading → outcome beat
         * instead of silently doing nothing until the next unrelated emission. */
        private fun retry() {
            _uiState.value = ComicSheetUiState.Loading
            viewModelScope.launch {
                val detail = comicDetailLoader.observe(comicId).first()
                if (detail !=
                    null
                ) {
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
                    // #61: Success means the archive now agrees with Room, so the file stays ground
                    // truth on the next load. SkippedByPreference (#35) means Room is the only place
                    // holding this edit — it must outrank a stale file re-parse next time (see
                    // buildForm's resolve()).
                    MetadataWriteResult.Success ->
                        persistFullMetadataAndReturnToView(
                            state,
                            form,
                            metadata,
                            pendingWriteback = false,
                        )
                    MetadataWriteResult.SkippedByPreference ->
                        persistFullMetadataAndReturnToView(
                            state,
                            form,
                            metadata,
                            pendingWriteback = true,
                        )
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

        /** Shared tail of a successful (or withheld-by-preference) save — persists every form field
         * to Room (#61), not just the two [ComicDao.updateAfterMetadataWriteBack] can carry, then
         * returns the sheet to View mode. */
        private suspend fun persistFullMetadataAndReturnToView(
            state: ComicSheetUiState.Loaded,
            form: ComicMetadataForm,
            metadata: ComicMetadata,
            pendingWriteback: Boolean,
        ) {
            libraryRepository.updateComicFullMetadata(
                comicId = state.cwp.comic.id,
                title = form.title.ifBlank { null },
                seriesName = form.series.ifBlank { state.cwp.comic.seriesName ?: "" },
                issueNumber = form.issueNumber.toFloatOrNull(),
                volume = form.volume.toIntOrNull(),
                summary = form.summary.ifBlank { null },
                writer = form.writer.ifBlank { null },
                penciller = form.penciller.ifBlank { null },
                genre = form.genre.ifBlank { null },
                publisher = form.publisher.ifBlank { null },
                metadataYear = form.year.toIntOrNull(),
                readingDirection = form.readingDirection?.name,
                pendingWriteback = pendingWriteback,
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

        private suspend fun enqueueRescan(seriesId: Long) {
            val library =
                runCatching { libraryRepository.getLibraryForSeries(seriesId) }.getOrNull()
                    ?: return
            // Reuse the single unique "library_scan" work (deduped + visible) rather than stacking
            // an invisible parallel full-library scan on every save.
            scanRepository.startScan(library.id, library.rootUri)
        }
    }
