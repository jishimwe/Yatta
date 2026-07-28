package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.jpishimwe.yatta.model.HeroFactLine
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.heroFactLines

/**
 * Below this width the marquee tightens: a smaller gutter, a narrower cover, a shorter type ladder
 * and two lines of name instead of three. It is the same object either way — a compact hero is not a
 * list row, which is the whole of defect D2.
 *
 * Mirrors Material's own compact/medium boundary, but measured off this hero's [BoxWithConstraints]
 * rather than the window size class, so it reacts to the hero's actual width and renders correctly in
 * an undersized preview.
 */
private val HeroCompactMaxWidth = 600.dp

/**
 * The most of the row's width the cover may take. The plate wants to be full-height, but height
 * alone can't decide it: a 600×600 window (split-screen, a DeX pane) would hand a 2:3 full-height
 * cover 400 dp and leave the name 128 dp, at which point no rung of the type ladder fits and a
 * poster-scale marquee degrades into an ellipsis. Whichever ceiling binds first wins.
 */
private const val COMPACT_COVER_WIDTH_FRACTION = 0.32f
private const val WIDE_COVER_WIDTH_FRACTION = 0.38f

/**
 * Drop order when the hero is short: the ghost numeral goes first (it is decoration), then the fact
 * line (it is ambient, and the info glyph carries the same facts in full, spelled out). The name, the
 * cover and the one button never drop. Measured against the height actually available, not guessed.
 */
private val NumeralMinContentHeight = 200.dp
private val FactLineMinContentHeight = 150.dp

/** The name may claim at most this much of the hero's height — the rest belongs to the base line. */
private const val TITLE_HEIGHT_SHARE = 0.5f

/** Fixed, so the gauge doesn't grow with the column and start reading as a rule under the text. */
private val ProgressSeamWidth = 180.dp

/**
 * The ghost numeral's digit size, as a share of the hero's content height.
 *
 * Derived from the *frame* rather than from the title, because the numeral is anchored to the frame:
 * it sits in the hero's top-right corner, which is the one region that is empty at every title length.
 * That placement is the third attempt. Ghosting it behind the title's first letter hid it (1-3 glyphs
 * is what a volume number is, and a `1` behind an `A` is a bare stem); anchoring it to the text
 * column's trailing edge collided with the line-ends of a long title and pushed it against the screen
 * edge. Anchored to the frame it cannot collide with either, and it balances the cover's mass.
 *
 * 0.26 leaves the numeral's box clear of a full three-line title once [HeroTopChromeClearance] is
 * taken off the top: title (<= 50% of content height) plus fact line, seam and action row is ~65% of
 * the frame, bottom-anchored, so what's left above it is the clearance plus the numeral and no more.
 */
private const val NUMERAL_HEIGHT_SHARE = 0.26f

/**
 * How far the numeral drops from the frame's top edge to clear the screen's own floating chrome.
 *
 * Both screens park a row of 44 dp glass circles in that strip — the library's search/manage/rescan/
 * settings cluster and Add FAB, series detail's back and find-metadata buttons — and the hero content
 * box starts at the same status-bar inset they do, so a `TopEnd` numeral lands underneath them. One
 * button height is exactly the overlap, because the chrome and this frame share their top edge.
 */
private val HeroTopChromeClearance = YattaButtonHeight

/**
 * The hero marquee — one composable, two screens, differing only in its subject.
 *
 * Cover art on the left, the name at poster scale with its volume number ghosted behind it, one
 * rotating fact line, a progress seam when there is progress, and one action row. Draws **no
 * backdrop**: the art is a screen-level layer ([HeroGround]) behind the grid, so the hero is
 * foreground only and has no edge of its own.
 *
 * [sharedElementKey] is the caller's call, not the subject's — see [HeroCoverPlate]. [primaryEnabled]
 * is false while a screen is in a mode the primary action would break out of (series detail's metadata
 * match mode: opening the reader on top of an in-progress match silently discards it).
 */
@Composable
fun YattaHero(
    subject: HeroSubject,
    seedColor: Color,
    onPrimaryClick: () -> Unit,
    onInfoClick: (ModalAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    sharedElementKey: String? = null,
    primaryEnabled: Boolean = true,
) {
    val modalController = requireGlassModalController()
    val anchorKey = remember(subject.sharedElementKey) { "hero-info-${subject.sharedElementKey}" }
    val facts = remember(subject) { heroFactLines(subject) }
    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // Observed on the Initial pass so watching for a touch never consumes one — the pager below still
    // gets its drags and the buttons still get their taps. A finger anywhere on the hero pauses the
    // fact rotation, rather than only a finger on the one line of text.
    var touched by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier =
            modifier.fillMaxWidth().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        touched = event.changes.any { it.pressed }
                    }
                }
            },
    ) {
        val compact = maxWidth < HeroCompactMaxWidth
        val gutter = if (compact) Spacing.lg else Spacing.xl
        val contentWidth = maxWidth - gutter * 2

        // The status-bar inset is the hero's, not the ground's: the art bleeds under the system bars,
        // the content does not. Both screens float their chrome (back button, search cluster) in that
        // same strip, overlapping the cover's top corner exactly as they did before the marquee.
        val contentHeight = maxHeight - statusBarInset - Spacing.lg * 2

        // Near-full-height when height binds, capped when width does — either way the width is
        // *computed*, so the name's column below is exactly what's left rather than a guessed share.
        val coverWidth =
            min(
                contentHeight * HERO_COVER_ASPECT,
                contentWidth *
                    if (compact) COMPACT_COVER_WIDTH_FRACTION else WIDE_COVER_WIDTH_FRACTION,
            )

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = gutter, vertical = Spacing.lg),
        ) {
            // Drawn first, so it is ground rather than content. `.value.sp` deliberately reads the
            // content height as a raw number: this glyph is decorative and semantically cleared, and
            // growing it with the user's font scale is the one thing that could make it collide with
            // the title it is placed to avoid.
            subject.numeral?.takeIf { contentHeight >= NumeralMinContentHeight }?.let { numeral ->
                HeroNumeral(
                    numeral = numeral,
                    digitSize = (contentHeight.value * NUMERAL_HEIGHT_SHARE).sp,
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = HeroTopChromeClearance),
                )
            }

            HeroMarquee(
                subject = subject,
                seedColor = seedColor,
                facts = facts,
                anchorKey = anchorKey,
                sharedElementKey = sharedElementKey,
                contentHeight = contentHeight,
                titleWidth = contentWidth - coverWidth - gutter,
                compact = compact,
                coverWidth = coverWidth,
                gutter = gutter,
                paused = touched,
                primaryEnabled = primaryEnabled,
                onPrimaryClick = onPrimaryClick,
                onInfoClick = { onInfoClick(modalController.anchorFor(anchorKey)) },
            )
        }
    }
}

@Composable
private fun HeroMarquee(
    subject: HeroSubject,
    seedColor: Color,
    facts: List<HeroFactLine>,
    anchorKey: String,
    sharedElementKey: String?,
    contentHeight: Dp,
    titleWidth: Dp,
    compact: Boolean,
    coverWidth: Dp,
    gutter: Dp,
    paused: Boolean,
    primaryEnabled: Boolean,
    onPrimaryClick: () -> Unit,
    onInfoClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(gutter),
    ) {
        HeroCoverPlate(
            coverPath = subject.coverPath,
            contentDescription = null,
            sharedElementKey = sharedElementKey,
            modifier = Modifier.width(coverWidth),
        )

        Box(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            // Bottom-anchored, not centred: the name, the facts and the button read as one block
            // sitting on the marquee's base line, with the ghost numeral rising behind the name.
            contentAlignment = Alignment.BottomStart,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                HeroPosterTitle(
                    title = subject.title,
                    maxWidth = titleWidth,
                    maxHeight = contentHeight * TITLE_HEIGHT_SHARE,
                    ladder = if (compact) HeroTitleLadderCompact else HeroTitleLadderWide,
                    maxLines = if (compact) 2 else 3,
                )

                if (facts.isNotEmpty() && contentHeight >= FactLineMinContentHeight) {
                    HeroFactLineView(facts = facts, paused = paused)
                }

                // The progress seam, not a second fact row: mid-read is the state the hero exists to
                // show, and a bar says it at a glance without competing for the one rotating slot.
                // Seed-tinted ink over the dimmed ground, clamped for contrast. Draws nothing at 0.
                //
                // Short, and inset from the fact line above it: at half the column width it started
                // at the same x and ran past the text, which read as an underline on the fact rather
                // than as a gauge of its own.
                CoverProgress(
                    fraction = subject.target?.progressFraction ?: 0f,
                    color = remember(seedColor) { clampSeed(seedColor) },
                    modifier = Modifier.padding(top = Spacing.xs).width(ProgressSeamWidth),
                )

                HeroActionRow(
                    subject = subject,
                    seedColor = seedColor,
                    anchorKey = anchorKey,
                    onPrimaryClick = onPrimaryClick,
                    onInfoClick = onInfoClick,
                    primaryEnabled = primaryEnabled,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
        }
    }
}
