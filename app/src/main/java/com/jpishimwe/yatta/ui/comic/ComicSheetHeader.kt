package com.jpishimwe.yatta.ui.comic

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.comicFacts
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetArtWidth
import com.jpishimwe.yatta.ui.designsystem.ObjectSheetHeader
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.comicFactsStrings
import com.jpishimwe.yatta.ui.designsystem.modalDismiss

/** SAF document format the app never offers a single-file share/view for — there is no one file to
 * hand another app, only a tree of pages. */
private const val FORMAT_FOLDER = "FOLDER"

/**
 * Thin adapter over the shared [ObjectSheetHeader] (modal-grammar plan Stage 3): builds this
 * sheet's eyebrow/facts/hand-offs/edit from [state] and hands them to the one header every
 * object-sheet-family surface now shares, so a title weight or art size fix here reaches
 * `CoverActionsSheet`/`PageActionsSheet` for free instead of drifting again.
 */
@Composable
internal fun ComicSheetHeader(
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
