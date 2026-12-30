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
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * How far the ground runs past the hero's base, and therefore how deep the dissolve is. The art is
 * solid for the hero's own height and fades across this overhang, so the grid's first row — which
 * starts exactly at the hero's base — emerges *out of* the artwork instead of arriving on a line.
 */
val HeroGroundOverhang = 48.dp

/** How many stops the base dissolve is sampled at — enough that the curve reads as a curve. */
private const val DISSOLVE_STOPS = 16

internal const val HERO_GROUND_CROSSFADE_MS = 200

internal fun heroGroundCrossfadeMillis(
    reducedMotion: Boolean,
    inspectionMode: Boolean,
): Int = if (reducedMotion || inspectionMode) 0 else HERO_GROUND_CROSSFADE_MS

/**
 * The ramp that fades the ground's art into the canvas.
 *
 * A `verticalGradient` interpolates *linearly between the stops you give it*, so a short list is a
 * chain of straight segments and every joint is a visible crease. The first version used four evenly
 * spaced stops on a front-loaded alpha ramp (`0 → .55 → .9 → 1`), which on device read as a hard onset
 * followed by a plateau — choppy, and worse over a dark near-black canvas where the whole ramp lives
 * in a narrow luminance band.
 *
 * This samples a **smoothstep** (`3t² − 2t³`) at [DISSOLVE_STOPS] points instead. Smoothstep's slope
 * is zero at both ends, so neither the top of the ramp (where the art is still solid) nor the bottom
 * (where the canvas takes over) has an edge to see — which is the whole point of a boundary-less base.
 */
private fun groundDissolve(canvas: Color): Brush {
    val stops =
        Array(DISSOLVE_STOPS) { i ->
            val t = i / (DISSOLVE_STOPS - 1f)
            t to canvas.copy(alpha = t * t * (3f - 2f * t))
        }
    return Brush.verticalGradient(*stops)
}

/**
 * The page's ground: a blurred, over-scaled cover behind a seed-colour glow, a legibility dim, a
 * top scrim for the status-bar icons, and a dissolve to canvas across its overhang.
 *
 * **This is a sibling of the hero, drawn above the grid — not behind it.** It is hoisted out of the
 * hero (which is why `gridHorizontalBleed` could go: a sibling never has the grid's `contentPadding`
 * applied, so it reaches the true screen edges for free) but *not* below the grid. The hero is
 * pinned and the grid scrolls under it: with the ground beneath the grid, the first scroll slides
 * cover art between the ground and the hero's text, and the marquee's title, button and dots end up
 * floating on whatever happens to be passing. The ground has to travel with the thing it grounds.
 *
 * The overhang is what keeps the plan's boundary-less base honest either way — at rest the first row
 * shows through the fade, and as it scrolls up it dissolves into artwork rather than clipping.
 *
 * When reduced motion is off the cover drifts via a slow infinite scale animation; when on, it holds
 * a static 1.20× over-scale so the blur halo never bleeds into the visible frame.
 */
@Composable
fun HeroGround(
    coverPath: String?,
    seedColor: Color,
    heroHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    val inspectionMode = LocalInspectionMode.current
    val crossfadeMillis = heroGroundCrossfadeMillis(reducedMotion, inspectionMode)

    // Reduced motion never creates the infinite transition at all — rather than creating it and
    // discarding its values, which would keep an 8-11s animation loop ticking (and recomposing
    // whatever reads it) underneath a static result nobody sees. A conditional composable call is
    // safe here: `reducedMotion` flips rarely, and both branches are internally consistent
    // (fresh `remember`/animation state either way).
    val driftScale: State<Float>
    val driftX: State<Float>
    if (reducedMotion) {
        driftScale = remember { mutableFloatStateOf(1.20f) }
        driftX = remember { mutableFloatStateOf(0f) }
    } else {
        val infiniteTransition = rememberInfiniteTransition(label = "heroGroundDrift")
        driftScale =
            infiniteTransition.animateFloat(
                initialValue = 1.10f,
                targetValue = 1.40f,
                animationSpec =
                    infiniteRepeatable(
                        // LinearEasing is deliberate here and the one exemption to
                        // motion-grounding §7 rule 2: an ambient drift that reverses forever has
                        // no arrival to decelerate into, and an eased ping-pong visibly stalls at
                        // both ends.
                        animation = tween(durationMillis = 8000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "driftScale",
            )
        driftX =
            infiniteTransition.animateFloat(
                initialValue = -20f,
                targetValue = 20f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 11000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "driftX",
            )
    }

    val bgColor = MaterialTheme.colorScheme.background
    val context = LocalContext.current

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(heroHeight + HeroGroundOverhang)
                // The clip belongs here, not at the call sites. The cover below is over-scaled up to
                // 1.4x and blurred with BlurredEdgeTreatment.Unbounded — that pairing is deliberate
                // (the halo must never reach the visible frame) but it means the image draws well
                // outside these bounds unless something crops it. Both pre-marquee call sites wrapped
                // the backdrop in their own clipToBounds; hoisting it to a screen-level layer dropped
                // that, and the halo bled ~250 px past the base dissolve and over the grid's first row.
                .clipToBounds(),
    ) {
        AsyncImage(
            // Crossfades onto the seed-glow underlay below instead of popping in bare
            // (motion-grounding §4) — the raw background is never visible while this decodes.
            // Disabled under reduced motion and inspection/preview mode because Coil's crossfade
            // advances on wall-clock time independently of Compose/system animator scale, which
            // both violates reduced motion and races Roborazzi golden captures (#121).
            model =
                remember(coverPath, context, crossfadeMillis) {
                    ImageRequest
                        .Builder(context)
                        .data(coverPath)
                        .crossfade(crossfadeMillis)
                        .build()
                },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .fillMaxSize()
                    // Reads driftScale/driftX inside the layer block, not in composition — a State
                    // read here only invalidates this layer's draw phase, instead of recomposing
                    // the whole AsyncImage node every frame of an 8-11s loop. GraphicsLayerScope is
                    // itself a Density, so `.dp.toPx()` needs no extra LocalDensity plumbing.
                    .graphicsLayer {
                        val scale = driftScale.value
                        scaleX = scale
                        scaleY = scale
                        translationX = driftX.value.dp.toPx()
                    }.blur(16.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
        )

        // Seed-color glow overlay
        Box(Modifier.fillMaxSize().background(seedColor.copy(alpha = 0.35f)))

        // Dark overlay — ensures text is always readable regardless of cover brightness
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.40f)))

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

        // The base dissolve, occupying exactly the overhang — so the art stays solid for the hero's
        // own height and only fades below it. (A dissolve taller than the overhang would start
        // veiling the hero's own action row, and would leave the grid's first row sitting under the
        // opaque end of the ramp rather than emerging from the fade.)
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(HeroGroundOverhang)
                    .align(Alignment.BottomCenter)
                    .background(remember(bgColor) { groundDissolve(bgColor) }),
        )
    }
}

/**
 * The hero's height: a proportion of the window, clamped to 220–520 dp.
 *
 * **The ceiling is what actually decides this on a tablet, not the proportion.** A Tab S11 in
 * portrait is 1691 dp tall, so 40 % is 676 dp and 46 % is 778 dp — both clamp, and the pre-marquee
 * 40 % and the marquee's brief 46 % therefore produced an identical 600 dp hero. Tuning the fraction
 * on this class of device is tuning a number nothing reads. Change the ceiling.
 *
 * 520 dp, chosen on hardware (polish-07 established this is a device call, not a paper one): the
 * marquee's total footprint is `heroHeight + HeroGroundOverhang`, so 520 puts the grid's first row at
 * 640 dp — near the 620 dp the pre-marquee hero occupied, which is the proportion that was already
 * judged right. The fraction stays at 40 % for the short windows where it still governs.
 *
 * Both heroes are pinned, so this is a permanent trade against rows visible.
 */
@Composable
fun rememberHeroHeight(): Dp {
    val density = LocalDensity.current
    val containerHeightPx = LocalWindowInfo.current.containerSize.height
    val containerHeightDp = with(density) { containerHeightPx.toDp() }
    return (containerHeightDp * 0.40f).coerceIn(220.dp, 520.dp)
}

@Preview(heightDp = 420)
@Composable
private fun HeroGroundPreview() {
    YattaTheme {
        HeroGround(coverPath = null, seedColor = Color(0xFF4A6FA5), heroHeight = 320.dp)
    }
}
