package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.YattaTheme

/** The ladder a wide marquee tries, largest first. Poster scale, stepping down only as far as it must. */
val HeroTitleLadderWide = listOf(64.sp, 56.sp, 48.sp, 40.sp, 34.sp, 28.sp)

/** Compact's ladder. Still display type — the point of the compact layout is that it is the same object. */
val HeroTitleLadderCompact = listOf(40.sp, 34.sp, 30.sp, 26.sp, 22.sp)

/**
 * The marquee's name, set as large as it will go.
 *
 * **Why measured rather than a fixed style:** a poster-scale title is a fixed size over a variable
 * string — it works at "Pluto" and falls apart at "20th Century Boys" — which is the same trap that
 * ruled out a ghosted wordmark in favour of a numeral. So the size is not chosen, it is *found*: the
 * largest rung of [ladder] whose layout actually fits [maxWidth] × [maxHeight] at [maxLines]. That
 * holds for long titles, narrow windows and large font scales alike, with no per-title heuristic.
 *
 * The numeral is not here. It used to ghost behind this text, and that failed twice on device for
 * opposite reasons — behind the title's first letter a 1–2 glyph number is a bare stem peeking around
 * the leading capital, and anchored to the column's trailing edge it collided with the line-ends of a
 * long title and got shoved against the screen edge. It is now anchored to the hero's frame instead,
 * in the one region that is empty at every title length; see [YattaHero].
 */
@Composable
fun HeroPosterTitle(
    title: String,
    maxWidth: Dp,
    maxHeight: Dp,
    ladder: List<TextUnit>,
    modifier: Modifier = Modifier,
    maxLines: Int = 3,
) {
    Text(
        text = title,
        style = posterStyle(rememberFittedTitleSize(title, maxWidth, maxHeight, ladder, maxLines)),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Poster type: display weight, tight leading, negative tracking — the same face as every other title. */
private fun posterStyle(fontSize: TextUnit) =
    TextStyle(
        fontFamily = BricolageGrotesque,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize,
        // 1.04 rather than the scale's ~1.15: at display sizes the default leading opens gaps a
        // two-line title reads as two separate lines across, instead of one block of name.
        lineHeight = fontSize * 1.04f,
        letterSpacing = (-0.02).em,
        color = Color.White,
    )

/**
 * The largest rung of [ladder] whose layout fits, or the smallest rung if none do (at which point
 * the title ellipsizes — a name that cannot fit in three lines of 22 sp is pathological).
 */
@Composable
private fun rememberFittedTitleSize(
    title: String,
    maxWidth: Dp,
    maxHeight: Dp,
    ladder: List<TextUnit>,
    maxLines: Int,
): TextUnit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(title, maxWidth, maxHeight, ladder, maxLines, measurer, density) {
        val widthPx = with(density) { maxWidth.roundToPx() }
        val heightPx = with(density) { maxHeight.roundToPx() }
        ladder.firstOrNull { size ->
            val result =
                measurer.measure(
                    text = title,
                    style = posterStyle(size),
                    overflow = TextOverflow.Ellipsis,
                    maxLines = maxLines,
                    constraints = Constraints(maxWidth = widthPx),
                )
            !result.hasVisualOverflow && result.size.height <= heightPx
        } ?: ladder.last()
    }
}

@Preview(widthDp = 500, heightDp = 260)
@Composable
private fun HeroPosterTitlePreview() {
    // White-on-transparent, so it needs a dark ground to read — the same backdrop it sits on in
    // YattaHero (a blurred, dimmed cover).
    YattaTheme {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF15171C)).padding(Spacing.lg)) {
            HeroPosterTitle(
                title = "20th Century Boys",
                maxWidth = 460.dp,
                maxHeight = 220.dp,
                ladder = HeroTitleLadderWide,
            )
        }
    }
}
