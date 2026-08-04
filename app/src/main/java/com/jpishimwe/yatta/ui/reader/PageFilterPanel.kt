package com.jpishimwe.yatta.ui.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.onSeedColor

/** Wider than the Display cluster it opens from — eight controls with sliders need the room — but
 * still well under `AnchoredGlassSheet`'s 620 dp default, so the page stays visible while you drag
 * a slider and watch it change. That live preview is the entire reason these are anchored panels
 * and not a full-bleed sheet. */
private val FilterPanelWidth = 420.dp

/**
 * The page-filter task panel — brightness/contrast/saturation/denoise, grayscale/sepia/sharpen, and
 * the reset / use-for-all-comics pair. Opened from the Display cluster's "Filters…" row and anchored
 * to it (chained anchoring).
 *
 * These lived *inside* the Display surface for exactly one iteration. They were the least-used
 * controls on it and the sole reason it stood tall enough to read as a settings screen, so the look
 * study's conclusion — filters move one level down, whatever else changes — put them back behind a
 * row. This keeps the task-panel family (`TaskPanelHeader`, a `YattaTonalButton` pair, never a
 * seeded primary); it is the cluster in front of it that is deliberately not one.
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
    YattaActionSheet(
        title = stringResource(com.jpishimwe.yatta.R.string.reader_filters_title),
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
        )
    }
}
