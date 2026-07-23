package com.jpishimwe.yatta.ui.comic

import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection

enum class ComicSheetMode {
    View,
    Edit,
}

/**
 * All-string editable mirror of [ComicMetadata] — numeric fields parse best-effort at save time so
 * free typing (e.g. "12.") never fights the text field. Owned by `ui.comic` (not shared with the
 * retired `ui.metadata.MetadataEditForm`) so this sheet has no dependency on files stage 6 deletes.
 */
data class ComicMetadataForm(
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

/**
 * State for the combined comic sheet (D2) — view · act · edit for **one** comic, replacing the
 * series-detail volume long-press's `CoverActionsSheet` and the standalone `MetadataEditSheet`.
 */
sealed interface ComicSheetUiState {
    data object Loading : ComicSheetUiState

    data object Error : ComicSheetUiState

    data class Loaded(
        val cwp: ComicWithProgress,
        val seriesName: String?,
        val metadata: ComicMetadata?,
        val isConvertible: Boolean,
        val mode: ComicSheetMode = ComicSheetMode.View,
        val form: ComicMetadataForm = ComicMetadataForm(),
        val lockedFields: Set<MetadataField> = emptySet(),
        /** Per-field values from the series' last confirmed match (D4) — empty when the series has
         * never been fetched. Only the fields [MetadataApplier][com.jpishimwe.yatta.data.metadata.write.MetadataApplier]
         * itself overlays from a fetch are present; Volume/Count are per-comic, out of scope for v1
         * (§8 risk note). */
        val fetchedValues: Map<MetadataField, String> = emptyMap(),
        /** Non-null only in [ComicSheetMode.Edit] — the form as it was when edit began (D7). */
        val formSnapshot: ComicMetadataForm? = null,
        /** Paired with [formSnapshot]; both are set/cleared together. */
        val lockedFieldsSnapshot: Set<MetadataField>? = null,
        val isSaving: Boolean = false,
        val error: String? = null,
    ) : ComicSheetUiState {
        /** Save is disabled until [form] or [lockedFields] differs from their snapshot (D7) — no
         * accidental no-op write-backs, since every save rewrites the archive and triggers a rescan. */
        val isDirty: Boolean
            get() =
                formSnapshot != null &&
                    (form != formSnapshot || lockedFields != lockedFieldsSnapshot)
    }
}

/**
 * The sheet's primary read affordance (task 4, polish-18) — purely a function of progress, so it's
 * unit-testable without the `@Composable` `stringResource` calls that resolve it to a label.
 */
sealed interface ComicSheetReadState {
    data object Read : ComicSheetReadState

    /** [page] is 1-indexed — the page a "Continue" tap would resume on. */
    data class Continue(
        val page: Int,
    ) : ComicSheetReadState

    data object ReadAgain : ComicSheetReadState
}

fun comicSheetReadState(cwp: ComicWithProgress): ComicSheetReadState {
    val progress = cwp.progress
    return when {
        progress?.completed == true -> ComicSheetReadState.ReadAgain
        progress != null -> ComicSheetReadState.Continue(page = progress.page + 1)
        else -> ComicSheetReadState.Read
    }
}

/** Which fields differ from the snapshot taken when edit began — the "edited" marker (D7). Pure. */
fun changedFields(
    form: ComicMetadataForm,
    snapshot: ComicMetadataForm?,
): Set<MetadataField> {
    if (snapshot == null) return emptySet()
    return buildSet {
        if (form.title != snapshot.title) add(MetadataField.Title)
        if (form.series != snapshot.series) add(MetadataField.Series)
        if (form.issueNumber != snapshot.issueNumber) add(MetadataField.IssueNumber)
        if (form.volume != snapshot.volume) add(MetadataField.Volume)
        if (form.summary != snapshot.summary) add(MetadataField.Summary)
        if (form.writer != snapshot.writer) add(MetadataField.Writer)
        if (form.penciller != snapshot.penciller) add(MetadataField.Penciller)
        if (form.genre != snapshot.genre) add(MetadataField.Genre)
        if (form.publisher != snapshot.publisher) add(MetadataField.Publisher)
        if (form.year != snapshot.year) add(MetadataField.Year)
    }
}

sealed interface ComicSheetEvent {
    /** The primary "Continue / Read / Read again" row (task 4). Intercepted by [ComicSheetContent]
     * before it reaches [ComicSheetViewModel] — opening the reader is the caller's concern (the
     * sheet has three entry points, and the reader's own must not offer this at all). */
    data object Read : ComicSheetEvent

    /** Re-runs the load after [ComicSheetUiState.Error] (task 8) — a one-shot re-read rather than
     * waiting on the live subscription, so the user gets explicit feedback from the tap. */
    data object Retry : ComicSheetEvent

    data object MarkRead : ComicSheetEvent

    data object MarkUnread : ComicSheetEvent

    data object SetAsSeriesCover : ComicSheetEvent

    data object Convert : ComicSheetEvent

    /** Routes to the comic's own series' "Find metadata" flow (modal-grammar plan Stage 4, task
     * 13) — one hop, no new flow. Caller's navigation to own, like [Read]: intercepted by
     * [ComicSheetContent] as [ComicSheetUiState.Loaded.cwp]'s `comic.seriesId`, never reaching
     * [ComicSheetViewModel]. Present only where the caller wires `onMatchMetadata` — the sheet has
     * more than one entry point, and the reader's is the one that needs it most (there is
     * otherwise no way to reach the match flow that owns a comic's metadata from inside it). */
    data object MatchMetadata : ComicSheetEvent

    /** Opens the comic's own series-detail screen (modal-grammar plan Stage 4, task 13) — fixes
     * the reader's dead end, where "Comic info…" used to be the end of the line. Same caller-
     * navigation shape as [MatchMetadata]/[Read]. */
    data object OpenSeries : ComicSheetEvent

    data object EnterEdit : ComicSheetEvent

    data object CancelEdit : ComicSheetEvent

    data object Save : ComicSheetEvent

    data class FieldChanged(
        val field: MetadataField,
        val value: String,
    ) : ComicSheetEvent

    data class ReadingDirectionSelected(
        val direction: ReadingDirection?,
    ) : ComicSheetEvent

    /** Toggles [MetadataField]'s membership in `lockedFields` — shields it from the next auto-fetch
     * overlay (D3/D5). Only meaningful in [ComicSheetMode.Edit]. */
    data class ToggleFieldLock(
        val field: MetadataField,
    ) : ComicSheetEvent

    /** Restores [field] to its [ComicSheetUiState.Loaded.fetchedValues] entry (D4). */
    data class ResetFieldToFetched(
        val field: MetadataField,
    ) : ComicSheetEvent
}
