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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * [AnchoredGlassSheet]'s preview. Kept out of that file to stay inside the 300-line budget — the
 * same pattern [YattaHeroPreviews] uses for [YattaHero].
 *
 * Unlike [GlassSheet], [AnchoredGlassSheet] resolves [requireGlassModalController] unconditionally
 * (to read a [ModalAnchor.Live] anchor's live bounds even for a [ModalAnchor.Fixed] open), so it
 * needs a real [GlassModalHost] to render at all — passing `hazeState = null` alone isn't enough.
 */
@Preview(widthDp = 900, heightDp = 500)
@Composable
private fun AnchoredGlassSheetPreview() {
    YattaTheme {
        GlassModalHost {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF202225))) {
                AnchoredGlassSheet(
                    onDismiss = {},
                    hazeState = null,
                    seedColor = null,
                    isTopmost = true,
                    anchor = ModalAnchor.Fixed(Rect(700f, 120f, 780f, 200f)),
                ) {
                    Column(modifier = Modifier.padding(Spacing.lg)) {
                        Text(
                            text = "Manage libraries",
                            style = MaterialTheme.typography.titleMedium,
                            color = GlassContentColor,
                        )
                        Text(
                            text = "Floating panel anchored to the button that opened it.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlassMutedColor,
                        )
                    }
                }
            }
        }
    }
}
