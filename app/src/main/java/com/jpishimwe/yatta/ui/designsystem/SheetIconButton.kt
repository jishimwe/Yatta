package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

private val SheetIconButtonSize = 40.dp
private val SheetIconButtonFill = Color.White.copy(alpha = 0.05f)

/**
 * A quiet circular affordance for a utility action living *inside* an already-glass surface — a
 * sheet's close (X) / edit (pencil), a Manage Libraries row's rescan/delete. Deliberately not
 * another [FloatingGlassCircle]: that primitive draws its own live blur, and stacking a second glass
 * material on top of a sheet's own would be glass-on-glass. This is the quieter register instead —
 * a barely-filled, [GlassBorderColor]-bordered circle, the same border every other glass edge in the
 * app already draws — so the control reads as intentional without competing with the sheet's own
 * material (polish-18 follow-up: these were bare Material `IconButton`s, the one place a stock
 * control with no shape/fill at rest survived after `YattaField`/`YattaButton` already fixed this
 * class of issue everywhere else).
 */
@Composable
fun SheetIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = GlassContentColor,
) {
    Box(
        modifier =
            modifier
                .size(SheetIconButtonSize)
                .clip(CircleShape)
                .background(SheetIconButtonFill)
                .border(Sizing.hairline, GlassBorderColor, CircleShape)
                .clickable(onClick = onClick, role = Role.Button),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Preview
@Composable
private fun SheetIconButtonPreview() {
    YattaTheme {
        Row(
            modifier = Modifier.background(Color(0xFF1A1B1F)).padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SheetIconButton(icon = YattaIcons.Close, contentDescription = "Close", onClick = {})
            SheetIconButton(icon = YattaIcons.Edit, contentDescription = "Edit", onClick = {})
        }
    }
}
