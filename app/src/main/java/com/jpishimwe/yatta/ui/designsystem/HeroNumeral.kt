package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.jpishimwe.yatta.model.HeroNumeral
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.heroNumeralLabel
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import com.jpishimwe.yatta.ui.theme.YattaTheme

/** The qualifier's share of the digits' size — small enough to read as a label, not a second number. */
private const val ABBREVIATION_SCALE = 0.17f

/**
 * Where Bricolage Grotesque's cap height sits below the top of its em box, as a fraction of font
 * size. The qualifier rides *on* the digits' cap line rather than their em-box top, which is what
 * makes `VOL 11` read as one lockup instead of a label floating above a number. Expressed as a
 * fraction of [digitSize] rather than a fixed dp so it holds at every numeral size and font scale.
 */
private const val CAP_HEIGHT_DROP = 0.19f

/** The gap between qualifier and digits, also proportional so the lockup scales as one thing. */
private const val LOCKUP_GAP = 0.06f

/**
 * Digits: faint enough to be ground, not text. The qualifier carries the meaning, so it sits higher.
 *
 * Heavier than the design exploration's `.14` / `.34`, because the real ground is a blurred cover
 * under a 40 % black dim and a seed glow, where 14 % white is not perceptible at all — the first
 * device pass showed no numeral whatsoever on any hero. Lighter than the `.30` / `.58` that pass then
 * settled on, because those were chosen for a numeral a quarter of this one's size: opacity and area
 * trade against each other, and holding both at once turns the ghost into a solid slab that outshouts
 * the name it is supposed to sit behind.
 *
 * The relationship is what matters and is preserved — the qualifier roughly twice the digits'
 * presence, so `VOL` reads as a label on a number rather than as part of it.
 */
private const val DIGIT_ALPHA = 0.18f
private const val ABBREVIATION_ALPHA = 0.40f

/**
 * The ghosted number the marquee's title crosses — `VOL 11`, `CH 42`, `#7`.
 *
 * A subject with no number at all still has no numeral: the caller passes null and this never
 * composes. What it no longer does is suppress a *known* number whose kind is unknown — see
 * [heroNumeralLabel].
 *
 * Decorative for accessibility — the same fact reaches a screen reader through the title and the
 * fact line, and a huge faint "11" announced on its own says nothing.
 *
 * [digitSize] is set by the caller, the only place that knows how much room the hero has.
 */
@Composable
fun HeroNumeral(
    numeral: HeroNumeral,
    digitSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val abbreviation = stringResource(heroNumeralLabel(numeral.kind))
    val density = LocalDensity.current
    val capDrop = with(density) { (digitSize * CAP_HEIGHT_DROP).toDp() }
    val gap = with(density) { (digitSize * LOCKUP_GAP).toDp() }

    Row(
        modifier = modifier.clearAndSetSemantics {},
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        Text(
            text = abbreviation,
            style =
                TextStyle(
                    fontFamily = HankenGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = digitSize * ABBREVIATION_SCALE,
                    letterSpacing = 0.08.em,
                    color = Color.White.copy(alpha = ABBREVIATION_ALPHA),
                ),
            maxLines = 1,
            modifier = Modifier.padding(top = capDrop),
        )
        Text(
            text = formatNumeralValue(numeral.value),
            style =
                TextStyle(
                    fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Black,
                    fontSize = digitSize,
                    // Tight to the glyphs: the default line height would pad the digits with empty
                    // leading the title then has to clear, which is what makes a ghost numeral read
                    // as a separate row above the name instead of as ground behind it.
                    lineHeight = digitSize,
                    letterSpacing = (-0.03).em,
                    color = Color.White.copy(alpha = DIGIT_ALPHA),
                ),
            maxLines = 1,
        )
    }
}

/** `11` not `11.0`, but `4.5` stays `4.5` — half-volumes are real. */
internal fun formatNumeralValue(value: Float): String =
    if (value % 1f == 0f) value.toInt().toString() else value.toString()

@Preview
@Composable
private fun HeroNumeralPreview() {
    // Ghost text against black, the same ground it sits on behind YattaHero's title.
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF15171C)).padding(Spacing.lg)) {
            HeroNumeral(
                numeral =
                    com.jpishimwe.yatta.model.HeroNumeral(
                        kind = NumberKind.Volume,
                        value = 11f,
                    ),
                digitSize = 96.sp,
            )
        }
    }
}
