package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaSlidingPillToggle
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.theme.YattaTheme

private const val PAGE_ACTIONS_ROW_ANCHOR_KEY = "reader-display-cluster-page-actions-row"
private const val FILTERS_ROW_ANCHOR_KEY = "reader-display-cluster-filters-row"

/** A real cover seed for the previews — the cluster never renders on the theme accent in production
 * (§2 seeds reader chrome), so a preview on `primary` would be a golden of a state that can't
 * happen. Same lilac `PageTracker`'s own preview uses. */
private val PreviewSeedColor = Color(0xFFC49BE0)

/**
 * The testable content behind [ReaderDisplayPanel] — state and events are already hoisted from
 * `ReaderViewModel` by `LoadedReader`, same as `PageActionsSheet`.
 *
 * Order: a one-row header (label + ✕) → reading mode (2×2) → direction → fit → auto-crop → a
 * [SheetTray] with "Filters…" and "Page actions…". No scroll and no height cap: at 340 dp wide with
 * the filters moved out, the whole cluster is ~360 dp tall — shorter than the ceiling would ever
 * bite, and a surface small enough not to need one is the point of the redesign.
 *
 * Both tray rows read their anchor **before** dismissing (chained anchoring): once the exit starts
 * the row's bounds are gone, and `PageActionsSheet`'s own "Comic info…" row is the precedent.
 */
@Composable
fun ReaderDisplayPanelContent(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    onOpenFilters: (ModalAnchor?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    // Selected states are fills bearing labels, so clampSeedFill + onSeedColor, never clampSeed
    // (§2's two-tier rule — the split exists because a pinned white label on a pastel seed lands
    // near 1.4:1).
    val seedFill = clampSeedFill(seedColor)
    val onSeedFill = onSeedColor(seedFill)
    val modalController = requireGlassModalController()
    // Closes through the sheet's exit animation — see LocalModalDismissRequest.
    val dismiss = modalDismiss(onDismiss)

    Column(
        modifier = modifier.fillMaxWidth().padding(bottom = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        // One row, not a TaskPanelHeader: the cluster is anchored to the button that opened it and
        // its groups label themselves, so a full header would be a third of the surface spent
        // restating where you already are. The ✕ stays — the anchored presentation draws neither
        // scrim nor drag handle, so without it there is no visible way out.
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.reader_display_title),
                style = MaterialTheme.typography.titleSmall,
                color = GlassContentColor,
                modifier = Modifier.weight(1f),
            )
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = dismiss,
            )
        }

        ClusterLabel(stringResource(R.string.reader_menu_mode))
        ReadingModeChips(
            selected = state.readingMode,
            onSelect = { onEvent(ReaderEvent.SetReadingMode(it)) },
            seedFill = seedFill,
            onSeedFill = onSeedFill,
        )

        // Mirrored from the top-bar pill (one event, two surfaces) — that pill stays as the one
        // display control worth a single tap mid-page. Hidden in webtoon exactly as the top bar's
        // own pill already gates itself.
        if (state.readingMode != ReadingMode.WebtoonVertical) {
            val directionOptionName =
                if (state.direction == ReadingDirection.Ltr) {
                    stringResource(R.string.reader_direction_ltr)
                } else {
                    stringResource(R.string.reader_direction_rtl)
                }
            // Named "Reading direction", not the enclosing "Reading mode" group: announcing
            // "Reading mode: LTR" would name the wrong setting, and once every selected control
            // wears the same seed fill a bare pill under four mode pills reads as a fifth mode.
            val directionLabel = stringResource(R.string.reader_display_direction)
            val directionSemantics =
                stringResource(
                    R.string.reader_toggle_semantics,
                    directionLabel,
                    directionOptionName,
                )
            ClusterLabel(directionLabel)
            YattaSlidingPillToggle(
                options = listOf(ReadingDirection.Ltr, ReadingDirection.Rtl),
                selectedOption = state.direction,
                onOptionSelected = { onEvent(ReaderEvent.SetDirection(it)) },
                labelProvider = {
                    stringResource(
                        if (it == ReadingDirection.Ltr) {
                            R.string.reader_direction_ltr
                        } else {
                            R.string.reader_direction_rtl
                        },
                    )
                },
                indicatorColor = seedFill,
                onIndicatorColor = onSeedFill,
                modifier =
                    Modifier
                        .padding(horizontal = Spacing.lg)
                        .semantics { contentDescription = directionSemantics },
            )
        }

        val fitGroupLabel = stringResource(R.string.reader_menu_fit)
        ClusterLabel(fitGroupLabel)
        val fitSemantics =
            stringResource(
                R.string.reader_toggle_semantics,
                fitGroupLabel,
                readerFitModeName(state.fitMode),
            )
        YattaSlidingPillToggle(
            options = FitMode.entries,
            selectedOption = state.fitMode,
            onOptionSelected = { onEvent(ReaderEvent.SetFitMode(it)) },
            labelProvider = { readerFitModeShortName(it) },
            indicatorColor = seedFill,
            onIndicatorColor = onSeedFill,
            modifier =
                Modifier
                    .padding(horizontal = Spacing.lg)
                    .semantics { contentDescription = fitSemantics },
        )

        AutoCropRow(
            checked = state.filterSpec.autoCrop,
            onToggle = { onEvent(ReaderEvent.SetFilter(state.filterSpec.copy(autoCrop = it))) },
            seedFill = seedFill,
            onSeedFill = onSeedFill,
        )

        SheetTray(
            modifier =
                Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(top = Spacing.xs),
        ) {
            SheetAction(
                icon = YattaIcons.Image,
                label = stringResource(R.string.reader_filters_open),
                enabled = true,
                onClick = {
                    onOpenFilters(modalController.anchorFor(FILTERS_ROW_ANCHOR_KEY))
                    dismiss()
                },
                modifier = Modifier.modalAnchor(FILTERS_ROW_ANCHOR_KEY),
                dense = true,
            )
            SheetAction(
                icon = YattaIcons.MoreVert,
                label = stringResource(R.string.reader_page_actions_open),
                enabled = true,
                onClick = {
                    onOpenPageActions(modalController.anchorFor(PAGE_ACTIONS_ROW_ANCHOR_KEY))
                    dismiss()
                },
                modifier = Modifier.modalAnchor(PAGE_ACTIONS_ROW_ANCHOR_KEY),
                dense = true,
            )
        }
    }
}

/**
 * A group label sized for chrome, not for a settings screen — `labelMedium` in the muted glass ink,
 * against `SheetGroupLabel`'s `titleMedium`. At this scale a heavier head would out-shout the
 * controls under it; the panel this replaced read as generic partly because its labels were the
 * loudest thing on the surface.
 */
@Composable
private fun ClusterLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = GlassMutedColor,
        modifier = modifier.padding(horizontal = Spacing.lg).padding(top = Spacing.xs),
    )
}

@Preview(widthDp = 340, heightDp = 460)
@Composable
private fun ReaderDisplayPanelContentPreview() {
    YattaTheme {
        GlassModalHost {
            Surface(color = Color(0xFF1A1B1F)) {
                ReaderDisplayPanelContent(
                    state = fakeReaderStateLoaded(),
                    onEvent = {},
                    onOpenPageActions = {},
                    onOpenFilters = {},
                    onDismiss = {},
                    seedColor = PreviewSeedColor,
                )
            }
        }
    }
}

@Preview(widthDp = 340, heightDp = 420)
@Composable
private fun ReaderDisplayPanelContentWebtoonPreview() {
    YattaTheme {
        GlassModalHost {
            Surface(color = Color(0xFF1A1B1F)) {
                ReaderDisplayPanelContent(
                    state = fakeReaderStateLoaded().copy(readingMode = ReadingMode.WebtoonVertical),
                    onEvent = {},
                    onOpenPageActions = {},
                    onOpenFilters = {},
                    onDismiss = {},
                    seedColor = PreviewSeedColor,
                )
            }
        }
    }
}
