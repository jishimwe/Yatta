package com.jpishimwe.yatta.ui.comic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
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
                ComicSheetUiState.Error -> ComicSheetErrorBody(onDismiss)
                is ComicSheetUiState.Loaded ->
                    ComicSheetBody(
                        state = uiState,
                        onEvent = onEvent,
                        onDismiss = onDismiss,
                        paletteCache = paletteCache,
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
) {
    val reducedMotion = LocalReducedMotion.current
    Column(modifier = Modifier.fillMaxWidth()) {
        ComicSheetHeader(
            state = state,
            paletteCache = paletteCache,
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
                    onEvent = onEvent,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                ComicSheetViewBody(
                    state = state,
                    onEvent = onEvent,
                    onDismiss = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ComicSheetViewBody(
    state: ComicSheetUiState.Loaded,
    onEvent: (ComicSheetEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cwp = state.cwp
    val metadata = state.metadata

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
                cwp.comic.format,
                cwp.comic.pageCount,
                cwp.comic.fileUri,
                modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.lg),
            )
        }

        ComicSheetReadStatusToggle(
            completed = cwp.progress?.completed == true,
            onEvent = onEvent,
            modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        )

        Column(modifier = Modifier.padding(bottom = Spacing.sm)) {
            comicSheetActions(state).forEach { row ->
                SheetAction(
                    icon = row.icon,
                    label = row.label,
                    enabled = row.enabled,
                    onClick = {
                        onEvent(row.event)
                        if (row.dismissOnClick) onDismiss()
                    },
                    dense = true,
                )
            }
        }
    }
}

@Composable
private fun ComicSheetHeader(
    state: ComicSheetUiState.Loaded,
    paletteCache: CoverPaletteCache,
    onEvent: (ComicSheetEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val seedColor = rememberCoverSeedColor(state.cwp.comic.coverThumbPath, paletteCache)
    Box(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(seedColor.copy(alpha = 0.32f), Color.Transparent),
                        ),
                    ),
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            SheetCover(path = state.cwp.comic.coverThumbPath, modifier = Modifier.width(72.dp))
            Column(modifier = Modifier.weight(1f)) {
                state.seriesName?.takeIf { it.isNotBlank() }?.let { series ->
                    Text(
                        text = series.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = GlassMutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ComicSheetTitleFlip(state = state, onEvent = onEvent)
                val pageCount = state.cwp.comic.pageCount
                val pagesText =
                    if (pageCount > 0) {
                        pluralStringResource(
                            R.plurals.library_page_count_badge,
                            pageCount,
                            pageCount,
                        )
                    } else {
                        null
                    }
                Text(
                    text = listOfNotNull(state.cwp.comic.format, pagesText).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                )
            }
            if (state.mode == ComicSheetMode.View) {
                IconButton(onClick = { onEvent(ComicSheetEvent.EnterEdit) }) {
                    Icon(
                        YattaIcons.Edit,
                        contentDescription = stringResource(R.string.comic_sheet_edit),
                        tint = GlassContentColor,
                    )
                }
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    YattaIcons.Close,
                    contentDescription = stringResource(R.string.metadata_edit_close_desc),
                    tint = GlassContentColor,
                )
            }
        }
    }
}

/**
 * The title FLIP (D6) — the one element sharing identity between [ComicSheetMode.View]'s display
 * headline and [ComicSheetMode.Edit]'s Title input, so it morphs (crossfade + size) instead of the
 * rest of the header's hard cut. [Motion.effectsIntSize] is already "size interpolation paired with
 * effects-speed fades" — built for exactly this pairing. Collapses to an instant size change (fade
 * only) under [LocalReducedMotion], per rule 6.
 */
@Composable
private fun ComicSheetTitleFlip(
    state: ComicSheetUiState.Loaded,
    onEvent: (ComicSheetEvent) -> Unit,
) {
    val reducedMotion = LocalReducedMotion.current
    AnimatedContent(
        targetState = state.mode,
        transitionSpec = {
            (fadeIn(Motion.effects) togetherWith fadeOut(Motion.effects)).using(
                SizeTransform(clip = false) { _, _ ->
                    if (reducedMotion) tween(0) else Motion.effectsIntSize
                },
            )
        },
        label = "ComicSheetTitleFlip",
    ) { mode ->
        if (mode == ComicSheetMode.Edit) {
            YattaField(
                value = state.form.title,
                onValueChange = { onEvent(ComicSheetEvent.FieldChanged(MetadataField.Title, it)) },
                label = stringResource(R.string.metadata_edit_field_title),
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                text = ComicDisplayName.label(state.cwp.comic, state.seriesName),
                style = MaterialTheme.typography.headlineSmall,
                color = GlassContentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ComicSheetSkeleton(onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(72.dp)
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover)
                        .background(GlassBorderColor),
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    YattaIcons.Close,
                    contentDescription = stringResource(R.string.metadata_edit_close_desc),
                    tint = GlassContentColor,
                )
            }
        }
        LazyColumn(modifier = Modifier.weight(1f).padding(horizontal = Spacing.lg)) {
            items(3) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .padding(vertical = Spacing.sm)
                            .clip(RoundedCornerShape(4.dp))
                            .background(GlassBorderColor),
                )
            }
        }
    }
}

@Composable
private fun ComicSheetErrorBody(onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    YattaIcons.Close,
                    contentDescription = stringResource(R.string.metadata_edit_close_desc),
                    tint = GlassContentColor,
                )
            }
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(Spacing.xl),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.metadata_edit_load_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = GlassContentColor,
            )
        }
    }
}
