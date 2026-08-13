package com.jpishimwe.yatta.ui.comic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor

/**
 * The combined comic sheet's body (D2) — [ComicSheetMode.View] is an editorial detail card: a
 * cover-seed header, summary prose, fact chips, a credits grid, the file-facts strip, and the
 * former `CoverActionsSheet` action rows. [ComicSheetMode.Edit] ([ComicSheetEditBody]) swaps the
 * body for the field form; the swap and the header's title both animate (stage 5, D6).
 */
@Composable
fun ComicSheetContent(
    uiState: ComicSheetUiState,
    onEvent: (ComicSheetEvent) -> Unit,
    onDismiss: () -> Unit,
    paletteCache: CoverPaletteCache,
    modifier: Modifier = Modifier,
    /** Null from the reader's own "Comic info…" entry point — reading the comic already open is a
     * no-op the sheet must not offer (task 4, polish-18). Non-null everywhere else: series detail's
     * comic long-press supplies its own navigation. */
    onRead: (() -> Unit)? = null,
    /** Routes to the comic's own series' "Find metadata" flow (modal-grammar plan Stage 4, task
     * 13) — receives [ComicSheetUiState.Loaded.cwp]'s `comic.seriesId`. Null omits the tray row
     * entirely (see [ComicSheetEvent.MatchMetadata]'s doc). */
    onMatchMetadata: ((seriesId: Long) -> Unit)? = null,
    /** Opens the comic's own series-detail screen — fixes the reader's dead end. Null omits the
     * tray row (see [ComicSheetEvent.OpenSeries]'s doc). */
    onOpenSeries: ((seriesId: Long) -> Unit)? = null,
) {
    // Content-sized, not pinned to a fixed fraction: a short comic (little summary, few credits)
    // gets a short sheet. 92% of the available height is a ceiling, not a target — content beyond
    // it scrolls (each body's own weight(1f, fill = false) + verticalScroll) rather than pushing
    // the sheet off-screen.
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val maxSheetHeight = maxHeight * 0.92f
        Column(modifier = Modifier.fillMaxWidth().heightIn(max = maxSheetHeight)) {
            when (uiState) {
                ComicSheetUiState.Loading -> ComicSheetSkeleton(onDismiss)
                ComicSheetUiState.Error ->
                    ComicSheetErrorBody(
                        onDismiss = onDismiss,
                        onRetry = { onEvent(ComicSheetEvent.Retry) },
                    )
                is ComicSheetUiState.Loaded ->
                    ComicSheetBody(
                        state = uiState,
                        onEvent = onEvent,
                        onDismiss = onDismiss,
                        paletteCache = paletteCache,
                        onRead = onRead,
                        onMatchMetadata = onMatchMetadata,
                        onOpenSeries = onOpenSeries,
                    )
            }
        }
    }
}

@Composable
private fun ComicSheetBody(
    state: ComicSheetUiState.Loaded,
    onEvent: (ComicSheetEvent) -> Unit,
    onDismiss: () -> Unit,
    paletteCache: CoverPaletteCache,
    onRead: (() -> Unit)?,
    onMatchMetadata: ((seriesId: Long) -> Unit)?,
    onOpenSeries: ((seriesId: Long) -> Unit)?,
) {
    val reducedMotion = LocalReducedMotion.current
    val seedColor = rememberCoverSeedColor(state.cwp.comic.coverThumbPath, paletteCache)
    Column(modifier = Modifier.fillMaxWidth()) {
        ComicSheetHeader(
            state = state,
            seedColor = seedColor,
            onEvent = onEvent,
            onDismiss = onDismiss,
        )

        // Content leaves as a block and returns as a block (view mode is a read layout, not a
        // form) — the *fields* stagger in on the way back, inside ComicSheetEditBody. No key on
        // this swap: view and edit are never simultaneously "live" sources for the same content.
        // transitionSpec isn't a @Composable context, so this mirrors YattaTransitions.chromeIn/Out
        // by hand rather than calling them — reducedMotion is read above and captured by closure.
        AnimatedContent(
            targetState = state.mode,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(150)) togetherWith fadeOut(tween(150))
                } else {
                    (
                        fadeIn(
                            Motion.effects,
                        ) + slideInVertically(Motion.spatialIntOffset) { -it }
                    ) togetherWith
                        (
                            fadeOut(Motion.effects) +
                                slideOutVertically(Motion.spatialIntOffset) { -it }
                        )
                }
            },
            modifier = Modifier.weight(1f, fill = false),
            label = "ComicSheetMode",
        ) { mode ->
            if (mode == ComicSheetMode.Edit) {
                ComicSheetEditBody(
                    state = state,
                    seedColor = seedColor,
                    onEvent = onEvent,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                ComicSheetViewBody(
                    state = state,
                    seedColor = seedColor,
                    onEvent = onEvent,
                    onDismiss = onDismiss,
                    onRead = onRead,
                    onMatchMetadata = onMatchMetadata,
                    onOpenSeries = onOpenSeries,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ComicSheetViewBody(
    state: ComicSheetUiState.Loaded,
    seedColor: Color,
    onEvent: (ComicSheetEvent) -> Unit,
    onDismiss: () -> Unit,
    onRead: (() -> Unit)?,
    onMatchMetadata: ((seriesId: Long) -> Unit)?,
    onOpenSeries: ((seriesId: Long) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val cwp = state.cwp
    val metadata = state.metadata

    // Closes through the sheet's exit animation — see LocalModalDismissRequest.
    val dismiss = modalDismiss(onDismiss)

    // Read/MatchMetadata/OpenSeries are the caller's navigation to own, not a ViewModel concern —
    // intercepted here rather than reaching ComicSheetViewModel (see each event's doc).
    val dispatch: (ComicSheetEvent) -> Unit = { event ->
        when (event) {
            ComicSheetEvent.Read -> onRead?.invoke()
            ComicSheetEvent.MatchMetadata -> onMatchMetadata?.invoke(cwp.comic.seriesId)
            ComicSheetEvent.OpenSeries -> onOpenSeries?.invoke(cwp.comic.seriesId)
            else -> onEvent(event)
        }
    }

    val fill = clampSeedFill(seedColor)
    val onFill = onSeedColor(fill)

    Column(modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg),
        ) {
            metadata?.summary?.takeIf { it.isNotBlank() }?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassContentColor,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
            }

            ComicSheetChips(metadata, modifier = Modifier.padding(top = Spacing.lg))
            ComicSheetCredits(metadata, modifier = Modifier.padding(top = Spacing.lg))
            ComicSheetFileFacts(
                cwp.comic.fileUri,
                modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.lg),
            )
        }

        ComicSheetProgressRow(
            cwp = cwp,
            progressColor = fill,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )

        if (onRead != null) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm),
                horizontalArrangement = Arrangement.Center,
            ) {
                YattaPrimaryButton(
                    text = comicSheetReadLabel(comicSheetReadState(cwp)),
                    onClick = {
                        dispatch(ComicSheetEvent.Read)
                        dismiss()
                    },
                    containerColor = fill,
                    contentColor = onFill,
                    modifier = Modifier.widthIn(min = 180.dp),
                )
            }
        }

        SheetTray(
            modifier =
                Modifier.padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.sm,
                ),
        ) {
            comicSheetActions(
                state,
                hasMatchMetadata = onMatchMetadata != null,
                hasOpenSeries = onOpenSeries != null,
            ).forEach { row ->
                SheetAction(
                    icon = row.icon,
                    label = row.label,
                    enabled = row.enabled,
                    onClick = {
                        dispatch(row.event)
                        if (row.dismissOnClick) dismiss()
                    },
                    dense = true,
                )
            }
        }
    }
}
