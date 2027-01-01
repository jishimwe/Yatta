package com.jpishimwe.yatta.ui.reader

import androidx.annotation.StringRes
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Hoisted reader state. Emitted by [ReaderViewModel] as a `StateFlow`; the UI is a pure function
 * of it. [Error] is reserved for open-level failures — a single broken page rides on
 * [com.jpishimwe.yatta.reader.PageResult.Failed] and renders an error tile without leaving [Loaded].
 */
sealed interface ReaderUiState {
    /**
     * [isReopening] suppresses the library-cover entry overlay when an adjacent comic is opened
     * in-place (the overlay would show the wrong cover under a stale shared-element key).
     */
    data class Loading(
        val isReopening: Boolean = false,
    ) : ReaderUiState

    data class Loaded(
        val pageCount: Int,
        val currentPage: Int,
        val readingMode: ReadingMode = ReadingMode.Single,
        /**
         * True once the reading mode is an explicit choice — a selection from the reader chrome, or
         * a mode persisted for this comic — so the window-width default ([resolveReadingMode]) never
         * silently overrides it. Reset per (re)open; see [ReaderViewModel.open].
         */
        val readingModeUserPinned: Boolean = false,
        val direction: ReadingDirection = ReadingDirection.Ltr,
        val fitMode: FitMode = FitMode.Screen,
        /**
         * Sticky latch: true once the last page has been reached in *any* session for this comic,
         * false until then. Cleared only by an explicit Mark unread (`LibraryRepository`) — never by
         * paging backward. This must never be derived downward from the current page (e.g.
         * `currentPage >= pageCount - 1`); that expression answers "am I on the last page right now,"
         * not "have I finished this comic," and re-deriving it on every page turn silently wipes
         * completion the moment the reader steps back off the final page.
         */
        val completed: Boolean = false,
        val chromeVisible: Boolean = true,
        /** UI descriptor for the previous volume in series order; null at a series boundary. */
        val previous: NeighbourComic? = null,
        /** UI descriptor for the next volume in series order; null at a series boundary. */
        val next: NeighbourComic? = null,
        /**
         * Set by [ReaderViewModel.openAdjacent] instead of opening immediately, when a `Next`
         * over-pull targets a volume whose saved page is > 0 (#24) — the gesture alone is ambiguous
         * between "resume where I left off" and "I just finished the previous volume, start this one
         * fresh." Cleared implicitly on the next [open][ReaderViewModel] (a fresh [Loading] state
         * carries no [pendingVolumeSwitch]) or explicitly once [ReaderEvent.ResolveVolumeSwitch] is
         * dispatched. A `Previous` over-pull never sets this — resuming a volume you're stepping back
         * into has no such ambiguity.
         */
        val pendingVolumeSwitch: PendingVolumeSwitch? = null,
        /**
         * Stable identity key for the open comic (derived from URI). Used to re-key thumbnail
         * [androidx.compose.runtime.produceState] calls on in-place adjacent-volume reopens so
         * stale thumbnails from the previous comic never linger in the grid.
         */
        val comicKey: String = "",
        /**
         * "<Series> — Vol. XX" (via [com.jpishimwe.yatta.model.ComicDisplayName.label]), shown in
         * chrome in place of the raw page count. Null until resolved, or if the comic has no
         * library record — chrome falls back to the numeric page count in that case.
         */
        val seriesVolumeLabel: String? = null,
        /** The open comic's Room row id, resolved alongside [seriesVolumeLabel]; null on the same
         * no-library-record fallback. Lets `PageActionsSheet`'s "Comic info…" open the combined
         * comic sheet (D8, unified-modals stage 6) without the reader owning a `LibraryRepository`
         * lookup of its own. */
        val comicId: Long? = null,
        /** Writer credit, from [com.jpishimwe.yatta.reader.ComicSource.metadata] — feeds
         * `PageActionsSheet`'s identity header without a `LibraryRepository` metadata query. */
        val writer: String? = null,
        /** Publication year, from [com.jpishimwe.yatta.reader.ComicSource.metadata] — feeds
         * `PageActionsSheet`'s identity header without a `LibraryRepository` metadata query. */
        val year: Int? = null,
        /**
         * Colour/denoise/sharpen page filter, loaded per-comic → global on [ReaderEvent.Open] and
         * updated live by [ReaderEvent.SetFilter]/[ReaderEvent.ResetFilter]/
         * [ReaderEvent.SaveFilterAsDefault]. Defaults to [PageFilterSpec.None] (a no-op) so a comic
         * with no saved filter and no global default reads unfiltered.
         *
         * **Precedence, by design (phase5-remainder-plan §4.1):** a per-comic entry always shadows
         * the global default — including an explicit [PageFilterSpec.None] written by
         * [ReaderEvent.ResetFilter]. Resetting a comic that has an override therefore means "read
         * this comic unfiltered," not "fall back to whatever the global default is." That is the
         * documented fall-through order, not a bug — do not "fix" it by having Reset delete the
         * per-comic entry instead of writing `None` to it.
         */
        val filterSpec: PageFilterSpec = PageFilterSpec.None,
    ) : ReaderUiState

    data class Error(
        @param:StringRes val messageRes: Int,
    ) : ReaderUiState
}

/** Everything the UI can ask the reader to do. State flows down; these events flow up. */
sealed interface ReaderEvent {
    data class Open(
        val input: ComicInput,
        val startPage: Int? = null,
    ) : ReaderEvent

    data class PageChanged(
        val index: Int,
    ) : ReaderEvent

    data object ToggleChrome : ReaderEvent

    /**
     * [auto] marks a window-width-driven default switch (see [resolveReadingMode]) rather than an
     * explicit user selection: an automatic switch neither pins the mode nor persists it, so a
     * transient window resize never pollutes the per-comic saved mode.
     */
    data class SetReadingMode(
        val mode: ReadingMode,
        val auto: Boolean = false,
    ) : ReaderEvent

    data class SetDirection(
        val direction: ReadingDirection,
    ) : ReaderEvent

    /**
     * The direction pill's long-press "use for all comics" (#32, N7) — writes the *current*
     * on-screen direction to `AppSettingsStore.defaultReadingDirection` (rung 4 of
     * [resolveReadingDirection]'s chain), mirroring [SaveFilterAsDefault]'s shape exactly: a
     * one-shot write to the global key that leaves this comic's own pin/origin untouched. A plain
     * tap on the pill still only pins rung 1 — this is a separate, deliberate action.
     */
    data object PromoteDirectionToDefault : ReaderEvent

    data class SetFitMode(
        val mode: FitMode,
    ) : ReaderEvent

    /** Over-pull boundary gesture: close the current source and open the adjacent volume in-place.
     * When the target is `Next` and it has saved progress, this surfaces
     * [ReaderUiState.Loaded.pendingVolumeSwitch] instead of opening — see its KDoc. */
    data class OpenAdjacent(
        val direction: AdjacentDirection,
    ) : ReaderEvent

    /** The user's answer to [ReaderUiState.Loaded.pendingVolumeSwitch]'s prompt: `true` opens the
     * pending next volume at page 0, `false` opens it at its saved page (the pre-#24 default). */
    data class ResolveVolumeSwitch(
        val startFromBeginning: Boolean,
    ) : ReaderEvent

    /** Dismisses [ReaderUiState.Loaded.pendingVolumeSwitch] via System Back or outside tap without
     * switching volumes, keeping the reader in the current comic. */
    data object CancelVolumeSwitch : ReaderEvent

    /** Long-press page action: regenerate this comic's cover thumbnail from the given page. */
    data class SetCoverFromPage(
        val pageIndex: Int,
    ) : ReaderEvent

    /** From the filter sheet's sliders/toggles — updates [ReaderUiState.Loaded.filterSpec]
     * immediately; persistence to [com.jpishimwe.yatta.data.FilterSettingsStore] is debounced
     * (sliders emit continuously). */
    data class SetFilter(
        val spec: PageFilterSpec,
    ) : ReaderEvent

    /**
     * The filter sheet's reset button — sets *this comic's* spec to [PageFilterSpec.None] and
     * persists that per-comic (equivalent to `SetFilter(PageFilterSpec.None)`, debounced the same
     * way). It does not touch the global default, and it does not make this comic fall back to the
     * global default — an explicit `None` still shadows it (see
     * [ReaderUiState.Loaded.filterSpec]'s KDoc).
     */
    data object ResetFilter : ReaderEvent

    /**
     * The filter sheet's "Set as default for all comics" action — writes the *current* on-screen
     * spec to the global key (`FilterSettingsStore.save(comicId = null, spec)`), leaving this
     * comic's own per-comic entry untouched. Saved **immediately**, never through the debounced
     * [SetFilter] path: this is a discrete, deliberate press, not a continuously-emitting slider, so
     * coalescing/delaying it would be wrong.
     */
    data object SaveFilterAsDefault : ReaderEvent
}
