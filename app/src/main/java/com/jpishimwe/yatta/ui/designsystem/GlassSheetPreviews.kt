package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * [GlassSheet]'s preview. Kept out of that file to stay inside the 300-line budget — the same
 * pattern [YattaHeroPreviews] uses for [YattaHero].
 *
 * [GlassSheet] takes [hazeState][GlassSheet] directly rather than through
 * [requireGlassModalController]'s default, so passing `null` here (that file's own escape hatch,
 * see its KDoc) renders the flat-fill fallback with no installed [GlassModalHost] — unlike
 * [YattaBottomSheet], which always needs one.
 */
@Preview(heightDp = 480)
@Composable
private fun GlassSheetPreview() {
    YattaTheme {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF202225))) {
            GlassSheet(onDismiss = {}, hazeState = null) {
                Column(modifier = Modifier.padding(Spacing.lg)) {
                    Text(
                        text = "Wind Breaker — Vol. 03",
                        style = MaterialTheme.typography.titleMedium,
                        color = GlassContentColor,
                    )
                    Text(
                        text = "CBZ · 182 pages",
                        style = MaterialTheme.typography.bodySmall,
                        color = GlassMutedColor,
                    )
                }
            }
        }
    }
}
