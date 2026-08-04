package com.jpishimwe.yatta.ui.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet

/**
 * Deliberately narrow. `AnchoredGlassSheet` defaults to 620 dp, which on a Tab S11 is a slab over
 * ~60 % of the page — and a menu that covers the thing it adjusts is the whole complaint the look
 * study opened with. 340 dp is where the 2×2 mode grid still fits two readable labels per row,
 * which is what sets the floor.
 */
private val DisplayClusterWidth = 340.dp

/**
 * The reader chrome's Display cluster (reader-display-panel plan; look study, direction B) —
 * reading mode, direction, fit and auto-crop, opened from [ReaderTopBar]'s overflow button and
 * anchored to it.
 *
 * **Built as chrome, not as a sheet.** The reader's vocabulary is small floating glass shapes with
 * air between them — a back circle, a title pill, a direction pill, the page dock — and the first
 * version of this surface was the only rectangle in that room: a full-height `YattaActionSheet`
 * carrying a Material settings screen's density. This is the same modal machinery, so anchored
 * entry, live glass, drag-dismiss and predictive back still come free from [YattaBottomSheet], at a
 * third of the size and with the header reduced to one quiet row.
 *
 * The eight page filters moved **one level down**, into [PageFilterPanel] behind a "Filters…" row:
 * they are the least-used controls here and were the sole reason this surface was tall enough to
 * read as a settings dump.
 *
 * [seedColor] is the comic's cover seed, already resolved by `LoadedReader` for the page dock —
 * design-language §2 puts reader chrome on the seed rather than the fixed brand accent.
 *
 * No ViewModel: [state] and [onEvent] are already hoisted from `ReaderViewModel` by `LoadedReader`,
 * exactly as `PageActionsSheet` does.
 */
@Composable
fun ReaderDisplayPanel(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    onOpenFilters: (ModalAnchor?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    YattaBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
        maxWidth = DisplayClusterWidth,
    ) {
        ReaderDisplayPanelContent(
            state = state,
            onEvent = onEvent,
            onOpenPageActions = onOpenPageActions,
            onOpenFilters = onOpenFilters,
            onDismiss = onDismiss,
            seedColor = seedColor,
        )
    }
}
