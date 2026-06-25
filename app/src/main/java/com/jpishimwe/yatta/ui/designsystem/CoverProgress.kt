package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Thin reading-progress bar drawn along the bottom of a cover (or under the hero). Replaces the
 * spinner-style ProgressRing, which read as "loading." Hidden when [fraction] is 0.
 */
@Composable
fun CoverProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFFF6B35),
    height: Dp = 3.dp,
) {
    if (fraction <= 0f) return
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(percent = 50))
                .background(Color.White.copy(alpha = 0.20f)),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(height)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(color),
        )
    }
}

@Preview
@Composable
private fun CoverProgressPreview() {
    YattaTheme {
        CoverProgress(fraction = 0.6f)
    }
}
