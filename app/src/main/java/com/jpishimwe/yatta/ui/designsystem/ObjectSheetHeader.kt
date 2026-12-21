package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaAccent
import com.jpishimwe.yatta.ui.theme.YattaTheme

/** One art size across the whole object-sheet family, so the same long-press gesture never
 * disagrees with itself on how big its subject's art is (modal-grammar plan, finding 1 / the
 * "object-sheet art size" open question — 72 dp, [ComicSheet][com.jpishimwe.yatta.ui.comic.ComicSheet]'s
 * own size, since these sheets open over a grid of near-identical spines). The caller still sizes
 * its own [art] slot with this constant — see that parameter's doc. */
val ObjectSheetArtWidth = 72.dp

/**
 * The shared header for the **object-sheet family** — `ComicSheet`, `SeriesSheet`,
 * `PageActionsSheet`: opened by long-pressing a *thing*, answering "what is this, how far am I,
 * what can I do to it." Contract (modal-grammar plan §Approach): seed wash → art
 * ([ObjectSheetArtWidth], one size) → eyebrow / name / facts → an optional progress line → a
 * trailing glyph row (hand-offs, then edit, then always close). Extracted from the pre-existing
 * `ComicSheetHeader`, already the more complete of the app's two prior headers — see
 * [TaskPanelHeader] for the sibling family this deliberately does *not* look like.
 *
 * [name] and [facts] are composable slots, not raw strings: `ComicSheet`'s title FLIP substitutes
 * a text field for [name] in edit mode (Stage 3 task 10), and every adopter's facts are really a
 * small stack (a fact line, sometimes a credit row, sometimes chips) rather than one string.
 * [art] is sized by the caller — only the caller knows whether it is a 2:3 cover or a square
 * thumbnail — but every adopter is expected to size it to [ObjectSheetArtWidth].
 *
 * [progressFraction] renders a [CoverProgress] line spanning the header's full width when
 * non-null (`CoverProgress` itself no-ops at `<= 0f`). [handoffs] is the quiet OS-hand-off glyph
 * cluster (share, show-in-files) `ComicSheetHeader` already draws; [onEdit] is the pencil, present
 * only for a sheet with an edit mode. [onClose] always renders — the family's one non-negotiable
 * control.
 */
@Composable
fun ObjectSheetHeader(
    art: @Composable () -> Unit,
    name: @Composable () -> Unit,
    onClose: () -> Unit,
    closeContentDescription: String,
    modifier: Modifier = Modifier,
    seedColor: Color? = null,
    eyebrow: String? = null,
    facts: (@Composable ColumnScope.() -> Unit)? = null,
    progressFraction: Float? = null,
    progressColor: Color = YattaAccent,
    handoffs: (@Composable RowScope.() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    editContentDescription: String? = null,
) {
    Box(modifier = modifier.fillMaxWidth()) {
        if (seedColor != null) {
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
        }
        Column(modifier = Modifier.fillMaxWidth().padding(Spacing.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                art()
                Column(modifier = Modifier.weight(1f)) {
                    if (eyebrow != null && eyebrow.isNotBlank()) {
                        Text(
                            text = eyebrow,
                            style = MaterialTheme.typography.labelSmall,
                            color = GlassMutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    name()
                    facts?.invoke(this)
                }
                if (handoffs != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        handoffs()
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (onEdit != null) {
                        SheetIconButton(
                            icon = YattaIcons.Edit,
                            contentDescription = editContentDescription,
                            onClick = onEdit,
                        )
                    }
                    SheetIconButton(
                        icon = YattaIcons.Close,
                        contentDescription = closeContentDescription,
                        onClick = onClose,
                    )
                }
            }
            if (progressFraction != null) {
                CoverProgress(
                    fraction = progressFraction,
                    color = progressColor,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                )
            }
        }
    }
}

@Preview
@Composable
private fun ObjectSheetHeaderPreview() {
    YattaTheme {
        Surface(color = Color(0xFF1A1B1F)) {
            ObjectSheetHeader(
                art = {
                    Box(
                        modifier =
                            Modifier
                                .width(ObjectSheetArtWidth)
                                .aspectRatio(2f / 3f)
                                .clip(YattaShapes.cover)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                },
                name = {
                    Text(
                        text = "Wind Breaker",
                        style = MaterialTheme.typography.titleMedium,
                        color = GlassContentColor,
                    )
                },
                onClose = {},
                closeContentDescription = "Close",
                seedColor = Color(0xFF4A6FA5),
                eyebrow = "Vol. 03",
                facts = {
                    Text(
                        text = "CBZ · 182 pages",
                        style = MaterialTheme.typography.bodySmall,
                        color = GlassMutedColor,
                    )
                },
                progressFraction = 0.4f,
                onEdit = {},
                editContentDescription = "Edit",
            )
        }
    }
}
