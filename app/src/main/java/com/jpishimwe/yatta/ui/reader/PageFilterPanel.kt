package com.jpishimwe.yatta.ui.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor

/** Wider than the Display panel it opens from — a slider needs travel to be worth dragging — but
 * still well under `AnchoredGlassSheet`'s 620 dp default, so the page stays visible while you drag
 * one and watch it change. That live preview is the entire reason these are anchored panels and not
 * a full-bleed sheet. */
private val FilterPanelWidth = 420.dp

/**
 * The page-filter panel — brightness/contrast/saturation/denoise, the three treatment toggles, and
 * the reset / use-for-all pair. Opened from the Display panel's sliders circle and anchored to it
 * (chained anchoring).
 *
 * **No title.** It matches its parent: both are anchored panels opened from a glyph button, and a
 * header restating "Filters" above four rows that already name themselves is the caption problem one
 * level up in a different costume. The ✕ moves into the action row, which is where
 * `ReaderDisplayPanelContent` puts it too — the anchored presentation draws neither scrim nor drag
 * handle, so a visible way out is still required (§6).
 *
 * These controls lived *inside* the Display surface for exactly one iteration. They were the
 * least-used things on it and the sole reason it stood tall enough to read as a settings screen, so
 * the look study's conclusion — filters move one level down, whatever else changes — put them back
 * behind a button.
 */
@Composable
fun PageFilterPanel(
    spec: PageFilterSpec,
    onEvent: (ReaderEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    val seedFill = clampSeedFill(seedColor)
    YattaBottomSheet(
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
        maxWidth = FilterPanelWidth,
    ) {
        PageFilterSection(
            spec = spec,
            onEvent = onEvent,
            seedFill = seedFill,
            onSeedFill = onSeedColor(seedFill),
            // Resolved here rather than in the section so the section stays preview-safe: this is
            // inside the sheet's own composition, where LocalModalDismissRequest is set, and it is
            // what makes ✕ play the sheet's exit instead of cutting straight to removal.
            onDismiss = modalDismiss(onDismiss),
        )
    }
}
