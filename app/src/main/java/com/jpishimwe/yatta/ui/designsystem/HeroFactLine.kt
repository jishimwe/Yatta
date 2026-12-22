package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.HeroFactLine
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import com.jpishimwe.yatta.ui.theme.YattaTheme
import kotlinx.coroutines.delay

/** How long each fact holds. Long enough to read twice; short enough that all four cycle in a sitting. */
private const val FACT_DWELL_MS = 4000L

/** Facts are ambient, not chrome — bright enough to read over the dimmed ground, quieter than the title. */
private const val FACT_ALPHA = 0.85f

/**
 * The marquee's one rotating fact line.
 *
 * The rotation is ambient texture, not the only route to the information: the hero's info glyph opens
 * the full sheet, so a fact scrolling past costs nothing. It pauses while [paused] is set (the hero is
 * being touched) and, under reduced motion, shows the first fact forever (motion-grounding §7 rule 6).
 *
 * Strings are resolved up front and blanks dropped, so a slot can never resolve to nothing and leave
 * the line missing for a dwell — with [heroFactLines][com.jpishimwe.yatta.model.heroFactLines]'s own
 * filtering this is belt-and-braces, but it makes the invariant local to the thing that depends on it.
 */
@Composable
fun HeroFactLineView(
    facts: List<HeroFactLine>,
    modifier: Modifier = Modifier,
    paused: Boolean = false,
) {
    val texts = facts.map { factText(it) }.filter { it.isNotBlank() }
    if (texts.isEmpty()) return

    val reducedMotion = LocalReducedMotion.current
    var index by remember(texts.size) { mutableIntStateOf(0) }

    if (!reducedMotion && texts.size > 1) {
        LaunchedEffect(texts.size, paused) {
            // Re-entered (not resumed) when `paused` clears, so lifting a finger gives the fact on
            // screen a full dwell rather than however much of one was left when the touch landed.
            while (!paused) {
                delay(FACT_DWELL_MS)
                index = (index + 1) % texts.size
            }
        }
    }

    val text = if (reducedMotion) texts.first() else texts[index.coerceAtMost(texts.lastIndex)]

    AnimatedContent(
        targetState = text,
        // fillMaxWidth, and no size animation: facts differ in width, so an AnimatedContent left to
        // animate its own bounds measures the incoming fact against the *outgoing* one's width and
        // clips it — on device that showed "Oogure Ito (Oh!grea", mid-word, with no ellipsis, for the
        // length of every transition. A constant-width container has nothing to animate, and
        // `clip = false` makes sure a stray height change can't crop a descender either.
        transitionSpec = {
            fadeIn(Motion.effects) togetherWith fadeOut(Motion.effects) using
                SizeTransform(clip = false)
        },
        label = "heroFactRotation",
        modifier = modifier.fillMaxWidth(),
    ) { current ->
        Text(
            text = current,
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HankenGrotesk,
                    color = Color.White.copy(alpha = FACT_ALPHA),
                ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The separator every fact line uses, matching the sheets' own fact rows. */
private const val SEPARATOR = " · "

@Composable
private fun factText(fact: HeroFactLine): String =
    when (fact) {
        is HeroFactLine.Position ->
            if (fact.isTome) {
                if (fact.read > 0) {
                    // +1: progress is a zero-based page index, the readout is one-based.
                    // Isolated whole so "p. 5/188" survives an RTL container intact (#46).
                    bidiIsolate(
                        stringResource(
                            R.string.reader_page_indicator_short,
                            fact.read + 1,
                            fact.total,
                        ),
                    )
                } else {
                    pluralStringResource(R.plurals.library_page_count_badge, fact.total, fact.total)
                }
            } else {
                if (fact.read > 0) {
                    pluralStringResource(
                        R.plurals.series_info_read_count,
                        fact.total,
                        fact.read,
                        fact.total,
                    )
                } else {
                    pluralStringResource(
                        R.plurals.library_volume_count_badge,
                        fact.total,
                        fact.total,
                    )
                }
            }

        is HeroFactLine.Creator -> fact.names.joinToString(SEPARATOR)

        is HeroFactLine.Details ->
            listOfNotNull(
                fact.year?.toString(),
                fact.demographic?.replaceFirstChar(Char::uppercase),
                fact.status?.replaceFirstChar(Char::uppercase),
            ).joinToString(SEPARATOR)

        is HeroFactLine.Genres -> fact.genres.joinToString(SEPARATOR)
    }

@Preview
@Composable
private fun HeroFactLineViewPreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color(0xFF15171C)).padding(Spacing.lg)) {
            HeroFactLineView(
                facts = listOf(HeroFactLine.Position(read = 71, total = 184, isTome = true)),
            )
        }
    }
}
