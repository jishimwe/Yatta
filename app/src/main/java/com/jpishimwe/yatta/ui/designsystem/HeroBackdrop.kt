package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Reusable blurred-cover backdrop shared by [HeroCarousel] and the series detail header. Renders a
 * blurred, over-scaled cover image behind a seed-color glow + top/bottom scrims. When reduced motion
 * is off, the cover drifts via a slow infinite scale animation; when on, it holds a static 1.22×
 * over-scale so the blur halo never bleeds into the visible frame.
 *
 * Pass an optional [content] slot to stack foreground content on top (used by the series header);
 * [HeroCarousel] omits the slot and stacks its own pager foreground above in a parent Box.
 */
@Composable
fun HeroBackdrop(
    coverPath: String?,
    seedColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable (() -> Unit)? = null,
) {
    val reducedMotion = rememberIsReducedMotion()

    val infiniteTransition = rememberInfiniteTransition(label = "heroBackdropDrift")
    val driftScale by infiniteTransition.animateFloat(
        initialValue = 1.10f,
        targetValue = 1.40f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "driftScale",
    )
    val driftX by infiniteTransition.animateFloat(
        initialValue = -20f,
        targetValue = 20f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 11000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "driftX",
    )

    val backdropScale = if (reducedMotion) 1.20f else driftScale
    val backdropOffsetX = if (reducedMotion) 0.dp else driftX.dp
    val bgColor = MaterialTheme.colorScheme.background
    val context = LocalContext.current

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            // Crossfades onto the seed-glow underlay below instead of popping in bare
            // (motion-grounding §4) — the raw background is never visible while this decodes.
            model =
                remember(coverPath, context) {
                    ImageRequest
                        .Builder(context)
                        .data(coverPath)
                        .crossfade(200)
                        .build()
                },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxSize()
                    .scale(backdropScale)
                    .offset(x = backdropOffsetX)
                    .blur(16.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
        )

        // Seed-color glow overlay
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(seedColor.copy(alpha = 0.35f)),
        )

        // Dark overlay — ensures text is always readable regardless of cover brightness
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.40f)),
        )

        // Top scrim — dark at top for status-bar icon contrast
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.4f)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent),
                        ),
                    ),
        )

        // Bottom scrim
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.5f)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, bgColor)),
                    ),
        )

        content?.invoke()
    }
}

/** Compute a consistent hero height: 40% of window height, clamped to 220–600 dp. */
@Composable
fun rememberHeroHeight(): androidx.compose.ui.unit.Dp {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return (screenHeightDp * 0.40f).dp.coerceIn(220.dp, 600.dp)
}

@Preview
@Composable
private fun HeroBackdropPreview() {
    YattaTheme {
        HeroBackdrop(
            coverPath = null,
            seedColor = Color(0xFF6650A4),
            modifier = Modifier.fillMaxWidth().height(280.dp),
        )
    }
}

@Preview
@Composable
private fun HeroBackdropWithContentPreview() {
    YattaTheme {
        HeroBackdrop(
            coverPath = null,
            seedColor = Color(0xFF6650A4),
            modifier = Modifier.fillMaxWidth().height(280.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Hero content", color = Color.White)
            }
        }
    }
}
