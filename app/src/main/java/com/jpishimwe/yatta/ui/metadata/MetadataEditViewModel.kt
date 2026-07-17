package com.jpishimwe.yatta.ui.metadata

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.LibraryRepository
import com.jpishimwe.yatta.data.ScanRepository
import com.jpishimwe.yatta.data.metadata.write.MetadataWriteResult
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import com.jpishimwe.yatta.data.scan.SafPermissions
import com.jpishimwe.yatta.di.IoDispatcher
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.reader.ComicSourceFactory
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

/** All-string editable mirror of [com.jpishimwe.yatta.model.ComicMetadata] — numeric fields parse
 * best-effort at save time so free typing (e.g. "12.") never fights the text field. */
data class MetadataEditForm(
    val title: String = "",
    val series: String = "",
    val issueNumber: String = "",
    val volume: String = "",
    val summary: String = "",
    val writer: String = "",
    val penciller: String = "",
    val genre: String = "",
    val publisher: String = "",
    val year: String = "",
    val readingDirection: ReadingDirection? = null,
)

enum class MetadataField {
    Title,
    Series,
    IssueNumber,
    Volume,
    Summary,
    Writer,
    Penciller,
    Genre,
    Publisher,
    Year,
}

sealed interface MetadataEditUiState {
    data object Loading : MetadataEditUiState

    data object Error : MetadataEditUiState

    data class Loaded(
        val comic: Comic,
        val form: MetadataEditForm,
        val isSaving: Boolean = false,
        val error: String? = null,
        val saved: Boolean = false,
    ) : MetadataEditUiState
}

sealed interface MetadataEditEvent {
    data class FieldChanged(
        val field: MetadataField,
        val value: String,
    ) : MetadataEditEvent

    data class ReadingDirectionSelected(
        val direction: ReadingDirection?,
    ) : MetadataEditEvent

    data object Save : MetadataEditEvent
}

/**
 * The manual editor — a form over one comic's [com.jpishimwe.yatta.model.ComicMetadata], opened as
 * a [com.jpishimwe.yatta.ui.metadata.MetadataEditSheet] from `SeriesDetail`'s cover long-press menu
 * (no fetch involved). Loads the comic's existing `ComicInfo.xml` (if any) via its
 * [com.jpishimwe.yatta.reader.ComicSource], lets the user edit every field the writer schema
 * supports, and persists through the same [MetadataWriter] + temp-then-replace path the auto-fetch
 * flow uses (Stage C/D of the metadata-fetch plan).
 *
 * Assisted-injected on [comicId] rather than reading it from a `SavedStateHandle` nav arg — this
 * VM lives in a [com.jpishimwe.yatta.ui.designsystem.rememberScopedViewModelStoreOwner]-scoped
 * store, not a nav-graph `ViewModelStoreOwner`.
 */
@HiltViewModel(assistedFactory = MetadataEditViewModel.Factory::class)
class MetadataEditViewModel
    @AssistedInject
    constructor(
        @Assisted private val comicId: Long,
        private val libraryRepository: LibraryRepository,
        private val comicSourceFactory: ComicSourceFactory,
        private val metadataWriter: MetadataWriter,
        private val scanRepository: ScanRepository,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(comicId: Long): MetadataEditViewModel
        }

        private val _uiState = MutableStateFlow<MetadataEditUiState>(MetadataEditUiState.Loading)
        val uiState: StateFlow<MetadataEditUiState> = _uiState.asStateFlow()

        /**
         * The file's `ComicInfo.xml` as loaded, kept so [save] can carry through the fields
         * [MetadataEditForm] doesn't model.
         *
         * `ComicInfoWriter` omits nulls and `CbzMetadataWriter` replaces `ComicInfo.xml` wholesale,
         * so a field this form never shows would otherwise be **deleted by saving an unrelated one** —
         * including the `Web` link a MangaDex fetch had just written. A field the form doesn't model
         * is not a field the user cleared.
         */
        private var loadedMetadata: ComicMetadata? = null

        init {
            viewModelScope.launch {
                val cwp = libraryRepository.getComicWithProgressById(comicId).first()
                if (cwp == null) {
                    _uiState.value = MetadataEditUiState.Error
                    return@launch
                }
                val comic = cwp.comic
                val existing =
                    runCatching {
                        withContext(ioDispatcher) {
                            val source = comicSourceFactory.open(cwp.toComicInput())
                            val metadata = source.metadata()
                            source.close()
                            metadata
                        }
                    }.getOrNull()
                loadedMetadata = existing

                val form =
                    MetadataEditForm(
                        title = existing?.title ?: comic.title.orEmpty(),
                        series = existing?.series ?: comic.seriesName.orEmpty(),
                        issueNumber =
                            (existing?.issueNumber ?: comic.issueNumber)
                                ?.toString()
                                .orEmpty(),
                        volume = existing?.volume?.toString().orEmpty(),
                        summary = existing?.summary.orEmpty(),
                        writer = existing?.writer.orEmpty(),
                        penciller = existing?.penciller.orEmpty(),
                        genre = existing?.genre.orEmpty(),
                        publisher = existing?.publisher.orEmpty(),
                        year = existing?.year?.toString().orEmpty(),
                        readingDirection = existing?.readingDirection,
                    )
                _uiState.value = MetadataEditUiState.Loaded(comic = comic, form = form)
            }
        }

        fun onEvent(event: MetadataEditEvent) {
            when (event) {
                is MetadataEditEvent.FieldChanged -> updateField(event.field, event.value)
                is MetadataEditEvent.ReadingDirectionSelected -> selectDirection(event.direction)
                MetadataEditEvent.Save -> save()
            }
        }

        private fun loaded() = _uiState.value as? MetadataEditUiState.Loaded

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

        private fun save() {
            val state = loaded() ?: return
            _uiState.value = state.copy(isSaving = true, error = null)
            viewModelScope.launch {
                // Fail fast on a legacy read-only library grant with an actionable message, rather
                // than a generic "storage failed" the user can only retry into. Resolve this
                // comic's own root, not just any library, now that a second one can exist.
                val library =
                    runCatching {
                        libraryRepository.getLibraryForSeries(state.comic.seriesId)
                    }.getOrNull()
                if (library != null &&
                    !SafPermissions.hasWritePermission(
                        context.contentResolver,
                        Uri.parse(library.rootUri),
                    )
                ) {
                    _uiState.value =
                        state.copy(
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
                        // Unlike the fields above, where blank genuinely means "delete it".
                        count = loadedMetadata?.count,
                        web = loadedMetadata?.web,
                        ageRating = loadedMetadata?.ageRating,
                        languageIso = loadedMetadata?.languageIso,
                    )
                val result =
                    metadataWriter.writeMetadata(
                        Uri.parse(state.comic.fileUri),
                        state.comic.format,
                        metadata,
                    )
                when (result) {
                    MetadataWriteResult.Success -> {
                        libraryRepository.updateComicAfterMetadataWriteBack(
                            comicId = state.comic.id,
                            seriesName = form.series.ifBlank { state.comic.seriesName ?: "" },
                            issueNumber = form.issueNumber.toFloatOrNull(),
                        )
                        enqueueRescan(state.comic.seriesId)
                        _uiState.value = state.copy(isSaving = false, saved = true)
                    }
                    is MetadataWriteResult.UnsupportedFormat ->
                        _uiState.value =
                            state.copy(
                                isSaving = false,
                                error = "Unsupported format: ${result.format}",
                            )
                    is MetadataWriteResult.Failed ->
                        _uiState.value = state.copy(isSaving = false, error = result.message)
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
    }
