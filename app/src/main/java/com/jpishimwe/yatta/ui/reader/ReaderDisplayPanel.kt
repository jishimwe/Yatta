package com.jpishimwe.yatta.ui.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet

/**
 * A ceiling, not a target — `AnchoredGlassSheet` already caps its content at 0.7 of the *window*,
 * so a naive `0.7f` here would multiply down to 49% of the screen, far too short once mode + fit +
 * auto-crop (Stage 1) and filters (Stage 2) all live in one panel. `MetadataMatchSheetContent`
 * already hit this trap and settled on 0.92; matching it yields 64% of the window on the anchored
 * (tablet) path and 92% on the compact bottom-sheet path — see the reader-display-panel plan's
 * "height cap compounds" trap.
 */
private const val DISPLAY_PANEL_MAX_HEIGHT_FRACTION = 0.92f

/**
 * The reader chrome's Display task panel (reader-display-panel plan) — reading mode, fit, auto-crop
 * and (Stage 2) the page filters, opened from [ReaderTopBar]'s overflow button and anchored to it.
 * Replaces the stock Material `DropdownMenu` `ReaderOverflowMenu` used to be — the one modal in the
 * app that bypassed `GlassModalHost` — and folds in the standalone `FilterSheet` two hops away.
 *
 * [seedColor] is the comic's cover seed, already resolved by `LoadedReader` for the page dock —
 * §2 puts reader chrome on the cover seed rather than the fixed brand accent. It tints the panel's
 * *selections* only; the header keeps `TaskPanelHeader`'s plain treatment, since a seed wash is
 * object-sheet vocabulary (§6) and this is a task panel.
 *
 * Task panel, not object sheet (design-language §6): it answers "do this job," not "what is this
 * thing," so it takes [YattaActionSheet] → `TaskPanelHeader`, never a seeded primary.
 *
 * No ViewModel: [state] and [onEvent] are already hoisted from `ReaderViewModel` by `LoadedReader`,
 * exactly as `PageActionsSheet` does today.
 */
@Composable
fun ReaderDisplayPanel(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    YattaActionSheet(
        title = stringResource(R.string.reader_display_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
        maxHeightFraction = DISPLAY_PANEL_MAX_HEIGHT_FRACTION,
    ) {
        ReaderDisplayPanelContent(
            state = state,
            onEvent = onEvent,
            onOpenPageActions = onOpenPageActions,
            onDismiss = onDismiss,
            seedColor = seedColor,
        )
    }
}
