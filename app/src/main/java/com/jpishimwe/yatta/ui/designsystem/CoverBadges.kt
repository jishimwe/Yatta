package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.theme.HankenGrotesk

/**
 * [icon] is an optional leading glyph (match mode's lock indicator) — still one job, TopStart,
 * informational only; the icon annotates *why*, not a second thing to tap.
 */
@Composable
fun CoverBadge(
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Box(
        modifier =
            modifier
                .background(Color.Black.copy(alpha = 0.65f), YattaShapes.chip)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = label,
                style =
                    MaterialTheme.typography.labelSmall.copy(
                        fontFamily = HankenGrotesk,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    ),
            )
        }
    }
}

@Composable
fun CoverCheckBadge(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .size(20.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = YattaIcons.Check,
            contentDescription = stringResource(R.string.series_volume_read_desc),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(14.dp),
        )
    }
}

/**
 * Whether a [CoverCard] is included in a batch operation — match mode's include/skip.
 *
 * Deliberately **not** [CoverCard]'s `completed`, which looks identical (an accent check) but means
 * something else: read is a fact about the comic, included is a decision about the operation in
 * front of you. Same glyph, different corner, different truth — so they get different types.
 */
enum class CoverSelection { Included, Excluded }

/**
 * The selection disc: filled accent check when included, hollow outline when not.
 *
 * A 28 dp disc rather than [CoverCheckBadge]'s 20 dp — this one is a *state*, read at a glance
 * across a grid, and it sits alone in the card's TopEnd corner that polish-11 emptied.
 */
@Composable
fun CoverSelectionBadge(
    selection: CoverSelection,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val included = selection == CoverSelection.Included
    Box(
        modifier =
            modifier
                .size(28.dp)
                .background(
                    if (included) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Black.copy(alpha = 0.55f)
                    },
                    CircleShape,
                ).border(
                    width = 1.5.dp,
                    color = if (included) Color.Transparent else Color.White.copy(alpha = 0.7f),
                    shape = CircleShape,
                ),
        contentAlignment = Alignment.Center,
    ) {
        if (included) {
            Icon(
                imageVector = YattaIcons.Check,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp),
            )
        } else {
            // No glyph: an empty ring is "not chosen". An × here would read as "remove", which is a
            // different promise than "this one stays behind".
            Box(Modifier.semantics { this.contentDescription = contentDescription })
        }
    }
}

/** A 48 dp [YattaShapes.action] disc — every interactive glyph over art gets this treatment. */
@Composable
fun CoverActionButton(
    icon: ImageVector,
    contentDescription: String,
    containerColor: Color,
    iconColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .size(Spacing.xxxl)
                .clip(YattaShapes.action)
                .background(containerColor)
                .clickable(onClickLabel = contentDescription, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Locates the title [Text] node in [CoverCardOverlayContrastTest] without depending on measured
 * geometry — same precedent as [CoverCard]'s own `testTag("cover_card")` macrobenchmark anchor.
 */
internal val CoverTitleTestTag = "cover_title"

/**
 * Title + read-check as one composed unit (the "bottom strip" of [CoverCard]'s slot contract).
 *
 * In [isOverlay] mode the title sits on a **two-piece** scrim (polish-20) rather than one gradient
 * behind itself: a fixed-height [CoverScrimRamp] fades transparent → [CoverScrimTopAlpha] just
 * above this strip, then the strip's own background ([coverTitleScrimBrush]) runs
 * [CoverScrimTopAlpha] → [CoverScrimBottomAlpha]. Every pixel a glyph can land on is therefore
 * already at or past the alpha that clears WCAG AA against light artwork. Progress renders inline
 * here, since an overlay has no separate cover/plate split to seam.
 *
 * In caption mode it's a solid plate fused to the cover's bottom edge (same shape, same width,
 * zero gap) so the title reads as physically part of its own cover rather than floating between it
 * and the next row — progress instead renders in [CoverProgressSeam], between the art and this
 * plate.
 *
 * The title reserves 2 lines' height (via `minLines`) in caption mode only, so every card in a grid
 * is the same height regardless of title length; an overlay strip floats inside the art and
 * contributes nothing to card height, so there it hugs its own title instead. Reserves end-padding
 * for [reserveActionInset] so a long title never runs under the BottomEnd action button.
 */
@Composable
fun CoverBottomStrip(
    title: String,
    completed: Boolean,
    progressFraction: Float,
    progressColor: Color?,
    reserveActionInset: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier,
) {
    val plateColor = MaterialTheme.colorScheme.surfaceVariant
    // Outer Column carries the caller's modifier and, in overlay mode, stacks the ramp directly
    // above the title block — a sibling, not a background on it, so the ramp's boundary can never
    // slide into the text no matter how tall the title block below it grows (see CoverScrimRamp).
    Column(modifier.fillMaxWidth()) {
        if (isOverlay) CoverScrimRamp(Modifier.fillMaxWidth())
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(if (isOverlay) coverTitleScrimBrush() else SolidColor(plateColor))
                    .padding(
                        start = Spacing.sm,
                        end = if (reserveActionInset) Spacing.xxxl + Spacing.xs else Spacing.sm,
                        top = Spacing.sm,
                        bottom = Spacing.sm,
                    ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (completed) {
                    CoverCheckBadge()
                    Spacer(Modifier.width(Spacing.xs))
                }
                val titleColor =
                    if (isOverlay) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                Text(
                    text = title,
                    style =
                        MaterialTheme.typography.labelMedium.copy(
                            fontFamily = HankenGrotesk,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor,
                        ),
                    maxLines = 2,
                    // Caption mode's minLines = 2 equalises card heights across a grid, which
                    // earns its keep there. Overlay's strip floats inside the art Box and
                    // contributes nothing to card height, so reserving a second line only makes a
                    // short title carry more scrim than it needs — and this plan's denser scrim
                    // makes that cost higher than before. A one-line title just hugs its own art.
                    minLines = if (isOverlay) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).testTag(CoverTitleTestTag),
                )
            }
            if (isOverlay && progressFraction > 0f) {
                CoverProgress(
                    fraction = progressFraction,
                    color = progressColor ?: MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
        }
    }
}

/** Fixed height of [CoverProgressSeam] — must match [CoverProgress]'s own default bar height. */
val CoverProgressSeamHeight = 3.dp

/**
 * The seam between cover art and its caption plate: empty when there's no reading progress,
 * otherwise the progress track itself. Reserving this space either way means a card's total
 * height never depends on whether it happens to have progress — the same band is either a closer
 * or an indicator, never extra height.
 */
@Composable
fun CoverProgressSeam(
    fraction: Float,
    color: Color?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().height(CoverProgressSeamHeight)) {
        if (fraction > 0f) {
            CoverProgress(
                fraction = fraction,
                color = color ?: MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxSize(),
                height = CoverProgressSeamHeight,
            )
        }
    }
}
