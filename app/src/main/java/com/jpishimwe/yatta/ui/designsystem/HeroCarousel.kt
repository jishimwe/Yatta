package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.window.core.layout.WindowWidthSizeClass
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import kotlinx.coroutines.delay

// ---------------------------------------------------------------------------
// Content model
// ---------------------------------------------------------------------------

sealed interface HeroPage {
    val coverPath: String?

    data class Tome(val comic: ComicWithProgress) : HeroPage {
        override val coverPath get() = comic.comic.coverThumbPath
    }

    data class SeriesPage(val series: Series) : HeroPage {
        override val coverPath get() = series.coverThumbPath
    }
}

enum class HeroKind { ContinueReading, RecentlyAdded, Library }

data class HeroContent(
    val pages: List<HeroPage>,
    val kind: HeroKind,
)

// ---------------------------------------------------------------------------
// HeroCarousel
// ---------------------------------------------------------------------------

@Composable
fun HeroCarousel(
    heroContent: HeroContent,
    paletteCache: CoverPaletteCache,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pages = heroContent.pages
    if (pages.isEmpty()) return

    val heroHeight = rememberHeroHeight()
    val pagerState = rememberPagerState { pages.size }
    val reducedMotion = rememberIsReducedMotion()

    if (!reducedMotion && pages.size > 1) {
        LaunchedEffect(pagerState) {
            while (true) {
                delay(5500L)
                if (!pagerState.isScrollInProgress) {
                    val next = (pagerState.currentPage + 1) % pages.size
                    pagerState.animateScrollToPage(next)
                }
            }
        }
    }

    val settledPage = pagerState.settledPage
    val seedColor = rememberCoverSeedColor(pages[settledPage].coverPath, paletteCache)

    Box(modifier = modifier.fillMaxWidth().height(heroHeight).clip(YattaShapes.hero)) {
        Crossfade(
            targetState = settledPage,
            animationSpec = tween(durationMillis = 600, easing = LinearEasing),
            label = "heroCrossfade",
        ) { p ->
            HeroBackdrop(
                coverPath = pages[p].coverPath,
                seedColor = seedColor,
                modifier = Modifier.fillMaxSize(),
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { p ->
            HeroForeground(
                page = pages[p],
                kind = heroContent.kind,
                onComicTap = onComicTap,
                onSeriesTap = onSeriesTap,
            )
        }

        if (pages.size > 1) {
            HeroDots(
                pageCount = pages.size,
                current = pagerState.currentPage,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = Spacing.md),
            )
        }
    }
}

@Composable
private fun HeroForeground(
    page: HeroPage,
    kind: HeroKind,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    val windowInfo = currentWindowAdaptiveInfo()
    val isExpanded =
        windowInfo.windowSizeClass.windowWidthSizeClass != WindowWidthSizeClass.COMPACT

    if (isExpanded) {
        HeroForegroundRow(page, kind, onComicTap, onSeriesTap)
    } else {
        HeroForegroundColumn(page, kind, onComicTap, onSeriesTap)
    }
}

@Composable
private fun HeroForegroundRow(
    page: HeroPage,
    kind: HeroKind,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.xl, vertical = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        HeroCoverThumb(page, Modifier.fillMaxHeight(0.75f).aspectRatio(2f / 3f))
        Column(modifier = Modifier.weight(1f)) {
            HeroTextBlock(page, kind)
            Spacer(Modifier.height(Spacing.md))
            HeroCta(page, kind, onComicTap, onSeriesTap)
            if (page is HeroPage.Tome) {
                Spacer(Modifier.height(Spacing.sm))
                HeroProgressRow(page.comic)
            }
        }
    }
}

@Composable
private fun HeroForegroundColumn(
    page: HeroPage,
    kind: HeroKind,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.lg, vertical = Spacing.lg),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroTextBlock(page, kind, centered = true)
        Spacer(Modifier.height(Spacing.md))
        HeroCta(page, kind, onComicTap, onSeriesTap)
        if (page is HeroPage.Tome) {
            Spacer(Modifier.height(Spacing.sm))
            HeroProgressRow(page.comic)
        }
    }
}

@Composable
private fun HeroTextBlock(
    page: HeroPage,
    kind: HeroKind,
    centered: Boolean = false,
) {
    val eyebrow =
        when {
            page is HeroPage.Tome -> "CONTINUE READING"
            kind == HeroKind.RecentlyAdded -> "RECENTLY ADDED"
            else -> "YOUR LIBRARY"
        }
    val title =
        when (page) {
            is HeroPage.Tome ->
                page.comic.comic.title ?: page.comic.comic.seriesName ?: "Untitled"
            is HeroPage.SeriesPage -> page.series.name
        }
    val subtitle =
        when (page) {
            is HeroPage.Tome ->
                "Page ${(page.comic.progress?.page ?: 0) + 1} of ${page.comic.comic.pageCount}"
            is HeroPage.SeriesPage ->
                "${page.series.comicCount} " +
                    if (page.series.comicCount == 1) "issue" else "issues"
        }

    val align = if (centered) TextAlign.Center else TextAlign.Start

    Text(
        text = eyebrow,
        style =
            MaterialTheme.typography.labelSmall.copy(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.24.em,
                color = MaterialTheme.colorScheme.primary,
            ),
        textAlign = align,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = title,
        style =
            MaterialTheme.typography.headlineMedium.copy(
                fontFamily = BricolageGrotesque,
                color = MaterialTheme.colorScheme.onBackground,
            ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
    )
    Text(
        text = subtitle,
        style =
            MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        textAlign = align,
    )
}

@Composable
private fun HeroCta(
    page: HeroPage,
    @Suppress("UNUSED_PARAMETER") kind: HeroKind,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    val label = if (page is HeroPage.Tome) "Resume" else "Open"
    Button(
        onClick = {
            when (page) {
                is HeroPage.Tome -> onComicTap(page.comic)
                is HeroPage.SeriesPage -> onSeriesTap(page.series.id)
            }
        },
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
        shape = RoundedCornerShape(50),
    ) {
        Text(label, fontFamily = HankenGrotesk, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HeroProgressRow(comic: ComicWithProgress) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CoverProgress(
            fraction = comic.progressFraction,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = "${(comic.progressFraction * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HeroCoverThumb(
    page: HeroPage,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .clip(YattaShapes.cover)
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val path = page.coverPath
        if (path != null) {
            AsyncImage(
                model = path,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Book,
                    contentDescription = null,
                    modifier = Modifier.size(40.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HeroDots(
    pageCount: Int,
    current: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(pageCount) { i ->
            if (i == current) {
                Box(
                    modifier =
                        Modifier
                            .height(6.dp)
                            .width(16.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary),
                )
            } else {
                Box(
                    modifier =
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)),
                )
            }
        }
    }
}
