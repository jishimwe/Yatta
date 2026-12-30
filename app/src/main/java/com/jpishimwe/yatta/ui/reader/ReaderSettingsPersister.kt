package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.data.AppSettingsStore
import com.jpishimwe.yatta.data.ComicSettings
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.data.FilterSettingsStore
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/**
 * [ReaderViewModel]'s settings-persistence collaborator — per-comic [ComicSettings] writes, the
 * debounced page-filter save pipeline, and the two "promote to app-wide default" writes. Plain
 * class constructed inside the VM (not `@Inject`ed); the VM keeps its own store references
 * unchanged so `onCleared`'s final `NonCancellable` flush doesn't depend on this collaborator's
 * (by-then-cancelled) [scope].
 *
 * **Debounce subtlety**: [resetPendingFilterSave] must be called on every (re)open even though it
 * writes no settings — the `null` emission itself resets [pendingFilterSave]'s debounce timer, so
 * a still-debouncing filter edit from the comic just left can never land under the new comic's id.
 * [currentComicId] is read lazily inside the collector (not captured at [queueFilterSave] time) so
 * the value still standing 400ms later — not the value at the moment of the edit — is what's saved.
 * Using `filterNotNull()` upstream of `debounce` instead would silently swallow the reset emission
 * without resetting the timer, which is exactly the stale-write bug this shape avoids.
 */
class ReaderSettingsPersister(
    private val settingsStore: ComicSettingsStore,
    private val appSettingsStore: AppSettingsStore,
    private val filterSettingsStore: FilterSettingsStore,
    private val scope: CoroutineScope,
    private val currentComicId: () -> String?,
) {
    private val pendingFilterSave = MutableStateFlow<PageFilterSpec?>(null)

    init {
        startFilterSaveCollector()
    }

    @OptIn(FlowPreview::class)
    private fun startFilterSaveCollector() {
        scope.launch {
            pendingFilterSave.debounce(FILTER_SAVE_DEBOUNCE_MS).collect { spec ->
                if (spec == null) return@collect
                val comicId = currentComicId() ?: return@collect
                filterSettingsStore.save(comicId, spec)
            }
        }
    }

    /** Resets the debounce pipeline for a (re)open — see class KDoc. */
    fun resetPendingFilterSave() {
        pendingFilterSave.value = null
    }

    /** Queues [spec] for debounced persistence against whatever comic is current 400ms from now. */
    fun queueFilterSave(spec: PageFilterSpec) {
        pendingFilterSave.value = spec
    }

    /** Persists [state] as [comicId]'s [ComicSettings]. [directionPinned] is threaded in rather
     * than read from VM-private origin bookkeeping this collaborator doesn't own. */
    fun persistSettings(
        comicId: String,
        state: ReaderUiState.Loaded,
        directionPinned: Boolean,
    ) {
        scope.launch {
            settingsStore.save(
                comicId,
                ComicSettings(
                    page = state.currentPage,
                    readingMode = state.readingMode,
                    direction = state.direction,
                    fitMode = state.fitMode,
                    // OR, not derive: a page turn may only ever *add* completion, never remove it
                    // (see Loaded.completed's KDoc) — state.completed already carries the latch
                    // from onPageChanged; the right-hand side just covers the same-tick case.
                    completed = state.completed || state.currentPage >= state.pageCount - 1,
                    readingModePinned = state.readingModeUserPinned,
                    // Anti-pollution invariant: a page turn persists the direction as a cache
                    // but only pins it when it actually came from an explicit user choice.
                    directionPinned = directionPinned,
                ),
            )
        }
    }

    /**
     * Writes [filterSpec] to the global key (`comicId = null`) — the current comic's own per-comic
     * entry is untouched. Saved immediately, bypassing [pendingFilterSave]'s debounce entirely:
     * this is a discrete button press, not a continuously-emitting slider, so there is nothing to
     * coalesce.
     */
    fun saveFilterAsDefault(filterSpec: PageFilterSpec) {
        scope.launch { filterSettingsStore.save(null, filterSpec) }
    }

    /** #32/N7: the direction pill's long-press — writes [direction] to rung 4 of
     * [resolveReadingDirection]'s chain. Deliberately does not touch the caller's per-comic
     * direction origin/pin: this is a global write, mirroring [saveFilterAsDefault]'s shape. */
    fun promoteDirectionToDefault(direction: ReadingDirection) {
        scope.launch { appSettingsStore.setDefaultReadingDirection(direction) }
    }

    private companion object {
        const val FILTER_SAVE_DEBOUNCE_MS = 400L
    }
}
