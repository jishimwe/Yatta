package com.jpishimwe.yatta.ui.comic

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.comicFacts
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetArtWidth
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetHeader
import com.jpishimwe.yatta.ui.designsystem.SheetAction
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.SheetTray
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.comicFactsStrings
import com.jpishimwe.yatta.ui.designsystem.modalDismiss
import com.jpishimwe.yatta.ui.designsystem.onSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor

/** SAF document format the app never offers a single-file share/view for — there is no one file to
 * hand another app, only a tree of pages. */
private const val FORMAT_FOLDER = "FOLDER"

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

private fun mimeTypeForComicFormat(format: String): String =
    if (format == "PDF") "application/pdf" else "application/octet-stream"

/** Shares the comic's own SAF document — already a `content://` URI the receiving app can read
 * directly, unlike the reader's page share, which extracts a plain [java.io.File] first and needs
 * `FileProvider` to make it accessible outside this app's sandbox (task 9, polish-18). */
private fun shareComic(
    context: Context,
    fileUri: String,
    format: String,
) {
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeTypeForComicFormat(format)
            putExtra(Intent.EXTRA_STREAM, Uri.parse(fileUri))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, null))
}

/** Hands the comic's document off to whatever app the system resolves for it — typically the Files
 * app the SAF tree was granted from, landing on this file. No `runCatching`-free guarantee across
 * every OEM file manager, so this is one of the behaviors this plan couldn't verify on a device. */
private fun showComicInFiles(
    context: Context,
    fileUri: String,
    format: String,
) {
    val intent =
        Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(fileUri), mimeTypeForComicFormat(format))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    runCatching { context.startActivity(intent) }
}

/**
 * Thin adapter over the shared [ObjectSheetHeader] (modal-grammar plan Stage 3): builds this
 * sheet's eyebrow/facts/hand-offs/edit from [state] and hands them to the one header every
 * object-sheet-family surface now shares, so a title weight or art size fix here reaches
 * `CoverActionsSheet`/`PageActionsSheet` for free instead of drifting again.
 */
@Composable
private fun ComicSheetHeader(
    state: ComicSheetUiState.Loaded,
    seedColor: Color,
    onEvent: (ComicSheetEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val dismiss = modalDismiss(onDismiss)
    val facts = comicFactsStrings(comicFacts(state.cwp))
    // Series name plus volume/issue (task 6) — the only place volume/issue appears at all when
    // the title is a real custom one, not a "Series — Vol. NN" restatement ComicDisplayName.label
    // already folds it into.
    val eyebrow =
        listOfNotNull(
            state.seriesName?.takeIf { it.isNotBlank() },
            facts.volumeLabel,
        ).joinToString(" · ").uppercase()
    val isViewMode = state.mode == ComicSheetMode.View
    val showHandoffs = isViewMode && state.cwp.comic.format != FORMAT_FOLDER

    ObjectSheetHeader(
        art = {
            SheetCover(
                path = state.cwp.comic.coverThumbPath,
                modifier = Modifier.width(ObjectSheetArtWidth),
            )
        },
        name = { ComicSheetTitleFlip(state = state, onEvent = onEvent) },
        onClose = onDismiss,
        closeContentDescription = stringResource(R.string.metadata_edit_close_desc),
        seedColor = seedColor,
        eyebrow = eyebrow.takeIf { it.isNotBlank() },
        facts = {
            Text(
                text = listOfNotNull(facts.format, facts.pageCount).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = GlassMutedColor,
            )
        },
        handoffs =
            if (showHandoffs) {
                {
                    SheetIconButton(
                        icon = YattaIcons.Share,
                        contentDescription = stringResource(R.string.comic_sheet_share),
                        onClick = {
                            shareComic(context, state.cwp.comic.fileUri, state.cwp.comic.format)
                            dismiss()
                        },
                    )
                    SheetIconButton(
                        icon = YattaIcons.FolderOpen,
                        contentDescription = stringResource(R.string.comic_sheet_show_in_files),
                        onClick = {
                            showComicInFiles(
                                context,
                                state.cwp.comic.fileUri,
                                state.cwp.comic.format,
                            )
                            dismiss()
                        },
                    )
                }
            } else {
                null
            },
        onEdit = if (isViewMode) ({ onEvent(ComicSheetEvent.EnterEdit) }) else null,
        editContentDescription = stringResource(R.string.comic_sheet_edit),
    )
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

/**
 * Deliberately content-sized, not [fillMaxHeight] — the sheet is measured while this is on screen,
 * and a skeleton that fills the height cap makes the panel open at nearly full height and then
 * visibly collapse onto the real (usually much shorter) body a moment later. Sized to approximate
 * the loaded header plus a few lines of summary instead, so the arrival of real content is a small
 * settle rather than a lurch.
 */
@Composable
private fun ComicSheetSkeleton(onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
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
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }
        Column(
            modifier =
                Modifier.fillMaxWidth().padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.lg,
                ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            repeat(3) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(GlassBorderColor),
                )
            }
        }
    }
}

/**
 * [onRetry] re-runs the load (task 8). There is no filename to show alongside it: this state fires
 * when the comic's own Room row is gone (the underlying [com.jpishimwe.yatta.model.Comic] this
 * sheet would need to name itself is exactly what's missing), so the message names the situation
 * instead of the file.
 */
@Composable
private fun ComicSheetErrorBody(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    // Content-sized for the same reason as ComicSheetSkeleton — a short message should not open a
    // full-height panel.
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.End,
        ) {
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.comic_sheet_load_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = GlassContentColor,
                textAlign = TextAlign.Center,
            )
            YattaTonalButton(
                text = stringResource(R.string.reader_retry),
                onClick = onRetry,
                modifier = Modifier.padding(top = Spacing.lg),
            )
        }
    }
}
