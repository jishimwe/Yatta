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
import androidx.compose.ui.unit.dp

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
                .background(Color.Black.copy(alpha = 0.30f))
                .drawBehind {
                    // Top inner scrim — the near lip of the recess, over the first ~12dp.
                    drawRect(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.22f), Color.Transparent),
                            endY = 12.dp.toPx(),
                        ),
                    )
                    // Bottom inner highlight — the far lip catching light.
                    val hairline = 1.dp.toPx()
                    drawRect(
                        color = Color.White.copy(alpha = 0.07f),
                        topLeft = Offset(0f, size.height - hairline),
                        size = Size(size.width, hairline),
                    )
                }.border(1.dp, Color.White.copy(alpha = 0.09f), YattaShapes.card)
                .padding(vertical = Spacing.xs),
        content = content,
    )
}
