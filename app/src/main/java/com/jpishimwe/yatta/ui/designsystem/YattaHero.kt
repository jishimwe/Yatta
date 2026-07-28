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
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.unit.TextUnit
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

/**
 * The ghost numeral's digit size, as a share of the hero's content height.
 *
 * Derived from the frame's height rather than from the title, because the numeral is ground: it must
 * not resize every time a name gains a line.
 *
 * It is anchored to the **leading** edge of the name's column — the x where the cover ends — which is
 * the fourth placement and the one the design exploration specified all along. The three before it
 * each failed for a different reason, and it is worth keeping them straight: behind the title's first
 * letter it was hidden (a `1` behind an `A` is a bare stem); anchored to the column's *trailing* edge
 * it collided with the line-ends of a long title and got shoved flush against the screen edge; parked
 * in the frame's top-right corner it could not collide with anything, but bought that safety by
 * abandoning the middle of the hero, leaving a ~520 x 360 dp void between the cover and itself.
 *
 * A leading anchor has a fixed x, so nothing can push it or clip it — the failure mode of attempt
 * two — while it fills the void of attempt three and puts the title back across its base, which is
 * the whole composition.
 *
 * 0.70, not the 0.26 the first device pass left behind. 0.26 was sized to leave the numeral's box
 * *clear* of the title, and clearance is the one thing this element must not have: the marquee's
 * premise is a ghost the name crosses, and a numeral that never touches the name is a corner tag with
 * a hole beside it. Measured on the Tab S11, 0.26 put the numeral's cap at 1.6x the title's where the
 * design is 5.5x, and left ~42 % of the hero holding nothing but blurred backdrop.
 *
 * 0.70 is the smallest share that restores contact. The numeral's box starts at
 * [HeroTopChromeClearance] below the frame's top and runs 78 % of the type size (its line height), so
 * it reaches roughly where a bottom-anchored one-line title begins — the same grazing overlap the
 * exploration had. Bigger is legible too; this is the floor, not a ceiling.
 */
private const val NUMERAL_HEIGHT_SHARE = 0.70f

/**
 * How far the numeral drops from the frame's top edge to clear the screen's own floating chrome.
 *
 * Both screens park a row of 44 dp glass circles in that strip — the library's search/manage/rescan/
 * settings cluster and Add FAB, series detail's back and find-metadata buttons — and the hero content
 * box starts at the same status-bar inset they do. One button height is exactly the overlap, because
 * the chrome and this frame share their top edge.
 *
 * Still needed now that the numeral is leading-anchored rather than parked in the top-right corner: a
 * wide numeral (three digits, or a long `CHAPTER`-class qualifier) reaches far enough right to pass
 * under the library's cluster, and the ghost is faint enough that chrome sitting on it reads as dirt
 * rather than as depth.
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
                // `.value.sp` deliberately reads the content height as a raw number: this glyph is
                // decorative and semantically cleared, and growing it with the user's font scale is
                // the one thing that could drive it off the frame.
                numeralDigitSize = (contentHeight.value * NUMERAL_HEIGHT_SHARE).sp,
                showNumeral = contentHeight >= NumeralMinContentHeight,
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
    numeralDigitSize: TextUnit,
    showNumeral: Boolean,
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
            // Declared first, so it is ground the name is drawn over rather than a sibling beside it.
            //
            // `wrapContentWidth(unbounded = true)` because this column's width is the *name's* budget,
            // not the numeral's: constrained to it, a three-digit chapter number at this size would
            // ellipsize, and an ellipsized numeral is worse than none. Unbounded it measures at its
            // natural width and bleeds right — off the frame if it must, which is what a marquee
            // numeral is supposed to do.
            subject.numeral?.takeIf { showNumeral }?.let { numeral ->
                HeroNumeral(
                    numeral = numeral,
                    digitSize = numeralDigitSize,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(top = HeroTopChromeClearance)
                            .wrapContentWidth(align = Alignment.Start, unbounded = true),
                )
            }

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

                // No progress seam here. It sat between the fact line and this row, and on device it
                // read as an *underline on the fact* rather than as a gauge — same starting x, near
                // enough the same width, 8 dp of air between them. Inset and shortened it was still
                // a rule under a line of text. The page it was reporting now rides on the primary
                // button, which is the thing that number is actually about.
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
