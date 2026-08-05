package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.GlassSegmentedControl
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.RecessBorder
import com.jpishimwe.yatta.ui.designsystem.RecessFill
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalAnchor
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.designsystem.requireGlassModalController
import com.jpishimwe.yatta.ui.theme.YattaTheme

private const val PAGE_ACTIONS_ANCHOR_KEY = "reader-display-page-actions-button"
private const val FILTERS_ANCHOR_KEY = "reader-display-filters-button"

/** A real cover seed for the previews — this panel never renders on the theme accent in production
 * (§2 seeds reader chrome), so a preview on `primary` would be a golden of a state that can't
 * happen. Same lilac `PageTracker`'s own preview uses. */
private val PreviewSeedColor = Color(0xFFC49BE0)

/**
 * The testable content behind [ReaderDisplayPanel] — three rows and nothing else:
 *
 * 1. reading mode, as a [GlassSegmentedControl];
 * 2. fit, the same;
 * 3. auto-crop · filters · page actions as 44 dp circles, with the ✕ pushed to the far end.
 *
 * **No captions and no title.** Every earlier version of this surface put a grey group label over
 * each control and a "Display" header over the lot, and that — not the palette, not the width — is
 * what made it read as a settings screen rather than as part of a comic reader. The controls name
 * their own selection instead, and the panel is anchored to the button that opened it, so a header
 * would spend a third of the surface restating where you already are.
 *
 * **The ✕ shares the action row** rather than owning a header strip: the anchored presentation draws
 * neither scrim nor drag handle, so a visible way out is required (design-language §6), but it need
 * not cost its own 44 dp of height. It is separated from the three action circles by the row's
 * `SpaceBetween`, so "leave" never sits flush against "do something".
 *
 * **Reading direction is deliberately absent.** It already has a home in [ReaderTopBar]'s pill, one
 * shape above this panel's own anchor; mirroring it into a second surface was duplication.
 *
 * Both modal-opening circles read their anchor **before** dismissing (chained anchoring): once the
 * exit starts the circle's bounds are gone, and `PageActionsSheet`'s own "Comic info…" row is the
 * precedent.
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
    // Selected segments and the lit auto-crop circle are fills bearing a glyph and a label, so
    // clampSeedFill + onSeedColor, never clampSeed (§2's two-tier rule — a pinned white label on a
    // pastel cover seed lands near 1.4:1).
    val seedFill = clampSeedFill(seedColor)
    val onSeedFill = onSeedColor(seedFill)
    val modalController = requireGlassModalController()
    // Closes through the sheet's exit animation — see LocalModalDismissRequest.
    val dismiss = modalDismiss(onDismiss)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(top = Spacing.md, bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        GlassSegmentedControl(
            options = ReadingMode.entries,
            selectedOption = state.readingMode,
            // Default `auto = false` — an explicit pick pins the mode, so the window-driven
            // spread⇄single resolver in `LoadedReader` then leaves it alone.
            onOptionSelected = { onEvent(ReaderEvent.SetReadingMode(it)) },
            groupName = stringResource(R.string.reader_menu_mode),
            iconProvider = { readerModeIcon(it) },
            labelProvider = { readerModeShortName(it) },
            nameProvider = { readerModeName(it) },
            selectedColor = seedFill,
            onSelectedColor = onSeedFill,
        )

        GlassSegmentedControl(
            options = FitMode.entries,
            selectedOption = state.fitMode,
            onOptionSelected = { onEvent(ReaderEvent.SetFitMode(it)) },
            groupName = stringResource(R.string.reader_menu_fit),
            iconProvider = { readerFitModeIcon(it) },
            labelProvider = { readerFitModeShortName(it) },
            nameProvider = { readerFitModeName(it) },
            selectedColor = seedFill,
            onSelectedColor = onSeedFill,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                // Auto-crop is a framing decision, not a colour one, so it stays up here beside fit
                // rather than moving down with the filters. As a circle it wears its own state —
                // lit means on — which is why it needs no label beside a switch.
                PanelCircleButton(
                    icon = YattaIcons.Crop,
                    contentDescription = stringResource(R.string.filter_auto_crop),
                    onClick = {
                        onEvent(
                            ReaderEvent.SetFilter(
                                state.filterSpec.copy(autoCrop = !state.filterSpec.autoCrop),
                            ),
                        )
                    },
                    selected = state.filterSpec.autoCrop,
                    selectedColor = seedFill,
                    onSelectedColor = onSeedFill,
                )
                PanelCircleButton(
                    icon = YattaIcons.Sliders,
                    contentDescription = stringResource(R.string.reader_filters_title),
                    onClick = {
                        onOpenFilters(modalController.anchorFor(FILTERS_ANCHOR_KEY))
                        dismiss()
                    },
                    modifier = Modifier.modalAnchor(FILTERS_ANCHOR_KEY),
                )
                PanelCircleButton(
                    icon = YattaIcons.MoreHoriz,
                    contentDescription = stringResource(R.string.reader_page_actions_open),
                    onClick = {
                        onOpenPageActions(modalController.anchorFor(PAGE_ACTIONS_ANCHOR_KEY))
                        dismiss()
                    },
                    modifier = Modifier.modalAnchor(PAGE_ACTIONS_ANCHOR_KEY),
                )
            }

            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = dismiss,
            )
        }
    }
}

/**
 * A 44 dp circular control drawn as a recess, matching [GlassSegmentedControl] beside it — inside an
 * already-glass panel a `FloatingGlassCircle`'s shadow and hairline would be glass on glass.
 *
 * [selected] fills it with the cover seed, which is the whole reason auto-crop can live here as a
 * glyph instead of as a labelled switch row.
 */
@Composable
private fun PanelCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    selectedColor: Color = Color.Unspecified,
    onSelectedColor: Color = Color.Unspecified,
) {
    Box(
        modifier =
            modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (selected) selectedColor else RecessFill)
                .border(1.dp, if (selected) Color.Transparent else RecessBorder, CircleShape)
                .toggleable(
                    value = selected,
                    role = Role.Button,
                    onValueChange = { onClick() },
                ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) onSelectedColor else GlassContentColor,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun readerModeIcon(mode: ReadingMode) =
    when (mode) {
        ReadingMode.Single -> YattaIcons.ModeSingle
        ReadingMode.Spread -> YattaIcons.ModeSpread
        ReadingMode.WebtoonVertical -> YattaIcons.ModeWebtoon
        ReadingMode.ContinuousHorizontal -> YattaIcons.ModeContinuous
    }

@Composable
private fun readerFitModeIcon(fit: FitMode) =
    when (fit) {
        FitMode.Width -> YattaIcons.FitWidth
        FitMode.Height -> YattaIcons.FitHeight
        FitMode.Screen -> YattaIcons.FitScreen
        FitMode.Smart -> YattaIcons.FitSmart
    }

@Preview(widthDp = 300, heightDp = 220)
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

@Preview(widthDp = 300, heightDp = 220)
@Composable
private fun ReaderDisplayPanelContentWebtoonPreview() {
    YattaTheme {
        GlassModalHost {
            Surface(color = Color(0xFF1A1B1F)) {
                ReaderDisplayPanelContent(
                    state =
                        fakeReaderStateLoaded().copy(
                            readingMode = ReadingMode.WebtoonVertical,
                            fitMode = FitMode.Width,
                        ),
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
