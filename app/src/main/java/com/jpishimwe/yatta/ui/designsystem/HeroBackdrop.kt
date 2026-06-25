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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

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
        initialValue = 1.22f,
        targetValue = 1.32f,
        animationSpec =
            infiniteRepeatable(
                animation = tween(durationMillis = 8000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
        label = "driftScale",
    )

    val backdropScale = if (reducedMotion) 1.22f else driftScale
    val bgColor = MaterialTheme.colorScheme.background

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = coverPath,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxSize()
                    .scale(backdropScale)
                    .blur(38.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
        )

        // Seed-color glow overlay
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(seedColor.copy(alpha = 0.35f)),
        )

        // Top scrim — fades to background
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxSize(0.4f)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(bgColor.copy(alpha = 0.6f), Color.Transparent),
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

/** Compute a consistent hero height: 30% of window height, clamped to 220–400 dp. */
@Composable
fun rememberHeroHeight(): androidx.compose.ui.unit.Dp {
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    return (screenHeightDp * 0.30f).dp.coerceIn(220.dp, 400.dp)
}
