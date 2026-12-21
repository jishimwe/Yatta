package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * The recess palette, named once. [SheetTray] is the tall case (it adds lip gradients on top of
 * these); a 44 dp control well — [GlassSegmentedControl], the display panel's circle buttons — takes
 * the fill and hairline alone, since lips read as noise at that height.
 *
 * Darker, never lighter: a white-alpha recess washes out over a bright cover behind the glass, the
 * same lesson the reader dock learned at 1.05:1.
 */
internal val RecessFill = Color.Black.copy(alpha = 0.30f)
internal val RecessBorder = Color.White.copy(alpha = 0.09f)

/**
 * A recessed "well" grouping a short list of action rows inside an already-glass sheet — the
 * combined comic sheet's in-app decisions (mark read, set cover, convert). Painted, not elevated:
 * Compose has no inset shadow (`shadow()` only casts outward), and a raised plane would need a cast
 * shadow that composites against the sheet's live Haze blur. A recess needs only paint drawn within
 * its own bounds — a dark fill, a hairline border, a short top scrim reading as the near lip, and a
 * bottom highlight reading as the far lip catching light — so it stays stable over whatever moves
 * behind the glass. Darker (not lighter) also survives a bright cover behind the sheet, the same
 * lesson the reader dock learned at 1.05:1: tint with darkness, not white alpha.
 */
@Composable
fun SheetTray(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            modifier
                .clip(YattaShapes.card)
                .background(RecessFill)
                .drawBehind {
                    // Top inner scrim — the near lip of the recess, over the first ~12dp.
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent),
                            endY = 12.dp.toPx(),
                        ),
                    )
                    // Bottom inner highlight — the far lip catching light.
                    val hairline = Sizing.hairline.toPx()
                    drawRect(
                        color = Color.White.copy(alpha = 0.07f),
                        topLeft = Offset(0f, size.height - hairline),
                        size = Size(size.width, hairline),
                    )
                }.border(Sizing.hairline, RecessBorder, YattaShapes.card)
                .padding(vertical = Spacing.xs),
        content = content,
    )
}

@Preview
@Composable
private fun SheetTrayPreview() {
    YattaTheme {
        Column(
            modifier = Modifier.background(Color(0xFF1A1B1F)).padding(Spacing.lg),
        ) {
            SheetTray {
                SheetAction(
                    icon = YattaIcons.MarkRead,
                    label = "Mark read",
                    enabled = true,
                    onClick = {},
                    dense = true,
                )
                SheetAction(
                    icon = YattaIcons.Convert,
                    label = "Convert to CBZ",
                    enabled = true,
                    onClick = {},
                    dense = true,
                )
            }
        }
    }
}
