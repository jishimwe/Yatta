package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/**
 * A single glass-bordered fact chip — the small pill used to surface a short metadata fact (genre,
 * status, reading direction, …) inside a glass sheet's fact row, e.g. `ComicSheetChips`.
 */
@Composable
fun GlassChip(label: String) {
    Box(
        modifier =
            Modifier
                .clip(YattaShapes.chip)
                .border(1.dp, GlassBorderColor, YattaShapes.chip)
                .padding(horizontal = Spacing.sm, vertical = 4.dp),
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium, color = GlassContentColor)
    }
}
