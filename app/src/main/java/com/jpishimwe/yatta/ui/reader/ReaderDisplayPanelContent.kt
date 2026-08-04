package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetGroupLabel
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

private const val PAGE_ACTIONS_ROW_ANCHOR_KEY = "reader-display-panel-page-actions-row"

/** A real cover seed for the previews — the panel never renders on the theme accent in production
 * (§2 seeds reader chrome), so a preview on `primary` would be a golden of a state that can't
 * happen. Same lilac `PageTracker`'s own preview uses. */
private val PreviewSeedColor = Color(0xFFC49BE0)

/**
 * The testable content behind [ReaderDisplayPanel] — state and events are already hoisted from
 * `ReaderViewModel` by `LoadedReader`, same as `PageActionsSheet`/[PageFilterSection].
 *
 * Sections in order: Reading mode (2×2 chips) → Fit (pill) → Auto-crop row → Filters
 * ([PageFilterSection], folded in from the old standalone `FilterSheet`) → a [SheetTray] with
 * "Page actions…". The scrollable region above the tray is
 * `Modifier.weight(1f, fill = false).verticalScroll(…)`, built directly inside this function's own
 * outer [Column] (the recipe `ComicSheetContent`'s `ComicSheetViewBody` already uses) so
 * `YattaActionSheet`'s `maxHeightFraction` caps the panel instead of pushing it off-screen, and the
 * tray stays pinned below whatever scrolls.
 *
 * [onOpenPageActions] chains the anchor from the "Page actions…" row into `PageActionsSheet` — the
 * only discoverable, keyboard-reachable route to it now that the overflow dropdown is gone.
 */
@Composable
fun ReaderDisplayPanelContent(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    onOpenPageActions: (ModalAnchor?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    seedColor: Color = MaterialTheme.colorScheme.primary,
) {
    // Every selected state in this panel is a *fill bearing a label*, so it goes through
    // clampSeedFill + onSeedColor rather than clampSeed — §2's two-tier rule, and the reason the
    // hero's CTA once landed at 1.4:1. The reader is a single-comic surface, so the accent is the
    // cover seed, not the fixed brand orange: the page dock sitting directly below this panel is
    // already seeded, and an orange panel beside a seeded dock is what made this read as imported
    // settings UI rather than reader chrome.
    val seedFill = clampSeedFill(seedColor)
    val onSeedFill = onSeedColor(seedFill)
    val modalController = requireGlassModalController()
    // Closes through the sheet's exit animation — see LocalModalDismissRequest.
    val dismiss = modalDismiss(onDismiss)

    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
        ) {
            val modeGroupLabel = stringResource(R.string.reader_menu_mode)
            SheetGroupLabel(modeGroupLabel)
            ReadingModeChips(
                selected = state.readingMode,
                onSelect = { onEvent(ReaderEvent.SetReadingMode(it)) },
                seedFill = seedFill,
                onSeedFill = onSeedFill,
            )
            // Mirrored from the top-bar pill (one event, two surfaces) — that pill stays as the
            // one display control worth a single tap mid-page. Hidden in webtoon exactly as the
            // top bar's own pill already gates itself.
            if (state.readingMode != ReadingMode.WebtoonVertical) {
                val directionOptionName =
                    if (state.direction == ReadingDirection.Ltr) {
                        stringResource(R.string.reader_direction_ltr)
                    } else {
                        stringResource(R.string.reader_direction_rtl)
                    }
                // Labelled "Reading direction", not the enclosing "Reading mode" group: the pill
                // sits inside that group visually, but announcing "Reading mode: LTR" would name
                // the wrong setting — the mode is Single page/Spread/…, the direction is LTR/RTL.
                val directionSemantics =
                    stringResource(
                        R.string.reader_toggle_semantics,
                        stringResource(R.string.reader_display_direction),
                        directionOptionName,
                    )
                // A caption, not a SheetGroupLabel: direction belongs *inside* the reading group,
                // but once every selected control in the panel wears the same seed fill, a bare
                // LTR/RTL pill sitting under four mode pills reads as a fifth mode. The lighter
                // weight names it without promoting it to a group of its own — same treatment the
                // filter sliders' own labels use.
                Text(
                    text = stringResource(R.string.reader_display_direction),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                    modifier =
                        Modifier
                            .padding(horizontal = Spacing.lg)
                            .padding(top = Spacing.md),
                )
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
                            .padding(top = Spacing.xs)
                            .semantics { contentDescription = directionSemantics },
                )
            }

            val fitGroupLabel = stringResource(R.string.reader_menu_fit)
            SheetGroupLabel(
                title = fitGroupLabel,
                modifier = Modifier.padding(top = Spacing.xl),
            )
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
                modifier = Modifier.padding(top = Spacing.xs),
            )

            SheetGroupLabel(
                title = stringResource(R.string.reader_display_filters_group),
                modifier = Modifier.padding(top = Spacing.xl),
            )
            PageFilterSection(
                spec = state.filterSpec,
                onEvent = onEvent,
                seedFill = seedFill,
                onSeedFill = onSeedFill,
            )
        }

        SheetTray(
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        ) {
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

// Previews wrap in GlassModalHost, like ReaderTopBarPreview does: the tray's "Page actions…" row
// modalAnchor and requireGlassModalController() both reach for the installed controller during
// composition and throw without one.

@Preview(widthDp = 420, heightDp = 700)
@Composable
private fun ReaderDisplayPanelContentTabletPreview() {
    YattaTheme {
        GlassModalHost {
            Surface(color = Color(0xFF1A1B1F)) {
                ReaderDisplayPanelContent(
                    state =
                        fakeReaderStateLoaded().copy(
                            filterSpec =
                                PageFilterSpec(
                                    brightness = 0.15f,
                                    contrast = -0.1f,
                                    saturation = 0.2f,
                                    denoise = 0.3f,
                                    sharpen = true,
                                ),
                        ),
                    onEvent = {},
                    onOpenPageActions = {},
                    onDismiss = {},
                    seedColor = PreviewSeedColor,
                )
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 500)
@Composable
private fun ReaderDisplayPanelContentPhonePreview() {
    YattaTheme {
        GlassModalHost {
            Surface(color = Color(0xFF1A1B1F)) {
                ReaderDisplayPanelContent(
                    state = fakeReaderStateLoaded(),
                    onEvent = {},
                    onOpenPageActions = {},
                    onDismiss = {},
                    seedColor = PreviewSeedColor,
                )
            }
        }
    }
}

@Preview(widthDp = 420, heightDp = 500)
@Composable
private fun ReaderDisplayPanelContentWebtoonPreview() {
    YattaTheme {
        GlassModalHost {
            Surface(color = Color(0xFF1A1B1F)) {
                ReaderDisplayPanelContent(
                    state = fakeReaderStateLoaded().copy(readingMode = ReadingMode.WebtoonVertical),
                    onEvent = {},
                    onOpenPageActions = {},
                    onDismiss = {},
                    seedColor = PreviewSeedColor,
                )
            }
        }
    }
}
