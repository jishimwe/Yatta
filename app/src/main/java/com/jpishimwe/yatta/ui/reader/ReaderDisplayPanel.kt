package com.jpishimwe.yatta.ui.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet

/**
 * Sized to its widest content, not to a fraction of the window: the two segmented controls at their
 * longest selection ("Continuous") come to ~250 dp, plus the sheet's own padding. Everything wider
 * than that was a wall — `AnchoredGlassSheet`'s 620 dp default put this over ~60 % of the page it
 * adjusts, and 340 dp still crossed a third of the window on a Tab S11 in portrait.
 */
private val DisplayPanelWidth = 300.dp

/**
 * The reader's Display panel — reading mode, fit, auto-crop, and the routes to page filters and page
 * actions. Opened from [ReaderTopBar]'s ⋮ and anchored to it.
 *
 * **One floating shape.** That is the constraint this design is built around, and it is the one the
 * previous attempt broke: unfolding these controls as loose chrome traded a single container for
 * five separate floating pieces, on a screen that already carries a back circle, a title pill, a
 * direction pill, the ⋮ and the page dock. A container is precisely the thing that collapses N
 * controls into one shape, and it is also what keeps this surface opening the way every other
 * surface in the app opens — the anchored container transform, predictive back, drag and the outside
 * tap all come from [YattaBottomSheet] rather than being hand-rolled here.
 *
 * What survives from the chrome attempt is the **control language**, which was never the problem:
 * [com.jpishimwe.yatta.ui.designsystem.GlassSegmentedControl]s whose selected segment grows to carry
 * its own word, so the group captions that made every earlier version read as a settings form are
 * deleted rather than restyled. See [ReaderDisplayPanelContent] for the anatomy.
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
        maxWidth = DisplayPanelWidth,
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
