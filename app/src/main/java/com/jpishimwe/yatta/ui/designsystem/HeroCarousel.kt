package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.HeroKind
import com.jpishimwe.yatta.model.HeroSubject
import com.jpishimwe.yatta.model.HeroSubjects
import com.jpishimwe.yatta.model.NumberKind
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.theme.YattaTheme
import kotlinx.coroutines.delay

/** How long a hero page holds before the pager advances itself. */
private const val AUTO_ADVANCE_MS = 7000L

/**
 * The library's pager around [YattaHero]. The only thing it adds to a single hero is more than one
 * page: the dots and the auto-advance both key off the subject count, so a one-page hero is the same
 * still marquee series detail shows, with no branch.
 *
 * The backdrop is *not* here — it is a screen-level layer behind the grid, and the screen crossfades
 * it as [onPageChanged] reports a new settled page.
 */
@Composable
fun HeroCarousel(
    heroSubjects: HeroSubjects,
    seedColor: Color,
    heroHeight: Dp,
    onPrimaryClick: (HeroSubject) -> Unit,
    onInfoClick: (HeroSubject, ModalAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    onPageChanged: (Int) -> Unit = {},
) {
    val subjects = heroSubjects.subjects
    if (subjects.isEmpty()) return

    val pagerState = rememberPagerState { subjects.size }
    val reducedMotion = LocalReducedMotion.current

    if (!reducedMotion && subjects.size > 1) {
        LaunchedEffect(pagerState) {
            while (true) {
                delay(AUTO_ADVANCE_MS)
                if (!pagerState.isScrollInProgress) {
                    pagerState.animateScrollToPage((pagerState.currentPage + 1) % subjects.size)
                }
            }
        }
    }

    val currentOnPageChanged by rememberUpdatedState(onPageChanged)
    LaunchedEffect(pagerState.settledPage) { currentOnPageChanged(pagerState.settledPage) }

    Box(modifier = modifier.fillMaxWidth().height(heroHeight)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val subject = subjects[page]
            YattaHero(
                subject = subject,
                seedColor = seedColor,
                onPrimaryClick = { onPrimaryClick(subject) },
                onInfoClick = { anchor -> onInfoClick(subject, anchor) },
                // Only tomes join a shared-element family here: a comic isn't shown as its own card
                // elsewhere on this screen, so there's no risk of two live sources for one key. Series
                // pages stay keyless — the same series is simultaneously visible in the grid/rail
                // below, and two live sources for one key is undefined behaviour (motion-grounding §1).
                sharedElementKey = (subject as? HeroSubject.Tome)?.sharedElementKey,
                modifier = Modifier.fillMaxSize(),
            )
        }

        if (subjects.size > 1) {
            // On the marquee's base line at the trailing edge, not the top: the top strip belongs to
            // the screen's own floating chrome (search pill, glass circles, Add FAB) and dots there
            // land underneath it — and, above that, inside the status bar.
            HeroDots(
                pageCount = subjects.size,
                current = pagerState.currentPage,
                seedColor = seedColor,
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .statusBarsPadding()
                        .padding(end = Spacing.xl, bottom = Spacing.xl),
            )
        }
    }
}

@Composable
private fun HeroDots(
    pageCount: Int,
    current: Int,
    seedColor: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The active dot is a seed-tinted mark on a dark backdrop — ink, not a fill.
        val dotColor = remember(seedColor) { clampSeed(seedColor) }
        repeat(pageCount) { i ->
            if (i == current) {
                Box(
                    modifier =
                        Modifier
                            .height(6.dp)
                            .width(24.dp)
                            .clip(YattaShapes.button)
                            .background(dotColor),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.3f)),
                )
            }
        }
    }
}

/**
 * Two subjects, so [HeroDots] renders — [YattaHero]'s own [HeroActionRow] carries a
 * [Modifier.modalAnchor], which needs a real [GlassModalHost] (see [YattaHeroPreviews]).
 */
@Preview(widthDp = 900, heightDp = 420)
@Composable
private fun HeroCarouselPreview() {
    val comic =
        Comic(
            id = 1L,
            seriesId = 1L,
            fileUri = "",
            comicHash = "hash",
            format = "CBZ",
            pageCount = 184,
            coverThumbPath = null,
            title = null,
            seriesName = "20th Century Boys",
            issueNumber = 11f,
            numberKind = NumberKind.Volume,
            addedAt = 0L,
        )
    val progress =
        ReadProgress(
            comicHash = "hash",
            page = 71,
            readingMode = ReadingMode.Single,
            direction = ReadingDirection.Ltr,
            fitMode = FitMode.Screen,
            completed = false,
            lastReadAt = 0L,
        )
    YattaTheme {
        GlassModalHost {
            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF15171C))) {
                HeroCarousel(
                    heroSubjects =
                        HeroSubjects(
                            subjects =
                                listOf(
                                    HeroSubject.Tome(ComicWithProgress(comic, progress)),
                                    HeroSubject.Tome(
                                        ComicWithProgress(
                                            comic.copy(id = 2L, seriesName = "Pluto"),
                                            null,
                                        ),
                                    ),
                                ),
                            kind = HeroKind.ContinueReading,
                        ),
                    seedColor = Color(0xFF4A6FA5),
                    heroHeight = 420.dp,
                    onPrimaryClick = {},
                    onInfoClick = { _, _ -> },
                )
            }
        }
    }
}
