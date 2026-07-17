package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowWidthSizeClass
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.ReadProgress
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import com.jpishimwe.yatta.ui.theme.YattaTheme
import kotlinx.coroutines.delay

val HeroCoverBottomOverflow = 20.dp
private val HeroCoverAspect = 2f / 3f

// ---------------------------------------------------------------------------
// Content model
// ---------------------------------------------------------------------------

sealed interface HeroPage {
    val coverPath: String?

    data class Tome(
        val comic: ComicWithProgress,
    ) : HeroPage {
        override val coverPath get() = comic.comic.coverThumbPath
    }

    data class SeriesPage(
        val series: Series,
    ) : HeroPage {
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

    val windowInfo = currentWindowAdaptiveInfo()
    val isExpanded = windowInfo.windowSizeClass.windowWidthSizeClass != WindowWidthSizeClass.COMPACT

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

    val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val coverWidth = (heroHeight - statusBarInset) * HeroCoverAspect

    Box(modifier = modifier.fillMaxWidth().height(heroHeight)) {
        Box(Modifier.fillMaxSize().clipToBounds()) {
            Crossfade(
                targetState = settledPage,
                animationSpec = Motion.effects,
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
                modifier = Modifier.fillMaxSize().padding(all = Spacing.lg),
            ) { p ->
                HeroForeground(
                    page = pages[p],
                    kind = heroContent.kind,
                    isExpanded = isExpanded,
                    seedColor = seedColor,
                    onComicTap = onComicTap,
                    onSeriesTap = onSeriesTap,
                )
            }

            if (pages.size > 1) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopCenter)
                            .width(coverWidth)
                            .padding(bottom = Spacing.md, top = Spacing.md),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    HeroDots(
                        pageCount = pages.size,
                        current = pagerState.currentPage,
                        seedColor = seedColor,
                    )
                }
            }

            HeroBottomStrip(
                page = pages[pagerState.currentPage],
                kind = heroContent.kind,
                startPadding = if (isExpanded) coverWidth + Spacing.xl + Spacing.md else Spacing.lg,
                seedColor = seedColor,
                onComicTap = onComicTap,
                onSeriesTap = onSeriesTap,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

@Composable
private fun HeroForeground(
    page: HeroPage,
    kind: HeroKind,
    isExpanded: Boolean,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    if (isExpanded) {
        HeroForegroundRow(page, kind, seedColor, onComicTap, onSeriesTap)
    } else {
        HeroForegroundColumn(page, kind, seedColor, onComicTap, onSeriesTap)
    }
}

@Composable
private fun HeroForegroundRow(
    page: HeroPage,
    kind: HeroKind,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        HeroCoverThumb(
            page,
            Modifier
                .statusBarsPadding()
                .fillMaxHeight()
                .aspectRatio(2f / 3f),
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .statusBarsPadding()
                    .padding(start = Spacing.md, top = Spacing.lg, bottom = Spacing.lg),
        ) {
            HeroTextBlock(page, kind, seedColor)
        }
    }
}

@Composable
private fun HeroForegroundColumn(
    page: HeroPage,
    kind: HeroKind,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    Column(
        modifier =
            Modifier.fillMaxSize().statusBarsPadding().padding(
                horizontal = Spacing.lg,
                vertical = Spacing.lg,
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        HeroTextBlock(page, kind, seedColor, centered = true)
    }
}

@Composable
private fun HeroTextBlock(
    page: HeroPage,
    kind: HeroKind,
    seedColor: Color,
    centered: Boolean = false,
) {
    val eyebrow =
        when {
            page is HeroPage.Tome -> stringResource(R.string.hero_eyebrow_continue)
            kind == HeroKind.RecentlyAdded -> stringResource(R.string.hero_eyebrow_recent)
            else -> stringResource(R.string.hero_eyebrow_library)
        }
    val title =
        when (page) {
            is HeroPage.Tome ->
                ComicDisplayName.label(page.comic.comic, page.comic.comic.seriesName)
            is HeroPage.SeriesPage -> page.series.name
        }
    val subtitle: String? =
        when (page) {
            is HeroPage.Tome -> null
            is HeroPage.SeriesPage -> {
                LocalResources.current.getQuantityString(
                    R.plurals.series_issue_count,
                    page.series.comicCount,
                    page.series.comicCount,
                )
            }
        }

    val align = if (centered) TextAlign.Center else TextAlign.Start

    // Ink on the hero's dark backdrop — clamped for >= 4.5:1 rather than drawn raw.
    val inkColor = remember(seedColor) { clampSeed(seedColor) }

    Text(
        text = eyebrow,
        style =
            MaterialTheme.typography.labelSmall.copy(
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.Bold,
                color = inkColor,
            ),
        textAlign = align,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = title,
        style =
            MaterialTheme.typography.headlineMedium.copy(
                fontFamily = BricolageGrotesque,
                color = Color.White,
            ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        textAlign = align,
    )
    if (subtitle != null) {
        Text(
            text = subtitle,
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White.copy(alpha = 0.75f),
                ),
            textAlign = align,
        )
    }
}

@Composable
private fun HeroCta(
    page: HeroPage,
    @Suppress("UNUSED_PARAMETER") kind: HeroKind,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
) {
    val label =
        if (page is HeroPage.Tome) {
            stringResource(
                R.string.hero_cta_resume,
            )
        } else {
            stringResource(R.string.hero_cta_open)
        }
    // The fill is an arbitrary cover-seed, so the label is derived from it rather than pinned to
    // white — `onSeedColor` guarantees >= 4.58:1, where a hardcoded white label landed near 1.4:1
    // on pastel seeds (design-language §2 / polish-10 V5).
    val fill = remember(seedColor) { clampSeedFill(seedColor) }
    YattaPrimaryButton(
        text = label,
        onClick = {
            when (page) {
                is HeroPage.Tome -> onComicTap(page.comic)
                is HeroPage.SeriesPage -> onSeriesTap(page.series.id)
            }
        },
        containerColor = fill,
        contentColor = onSeedColor(fill),
    )
}

@Composable
private fun HeroBottomStrip(
    page: HeroPage,
    kind: HeroKind,
    startPadding: Dp,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
    onSeriesTap: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = startPadding)
                .padding(top = 20.dp, bottom = Spacing.md)
                .padding(end = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        HeroCta(page, kind, seedColor, onComicTap, onSeriesTap)
        if (page is HeroPage.Tome) {
            CoverProgress(
                page.comic.progressFraction,
                modifier = Modifier.weight(1f),
                // Ink: a seed-tinted bar over the dark backdrop.
                color = remember(seedColor) { clampSeed(seedColor) },
            )
            Text(
                stringResource(
                    R.string.reader_page_indicator_short,
                    (page.comic.progress?.page ?: 0) + 1,
                    page.comic.comic.pageCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroCoverThumb(
    page: HeroPage,
    modifier: Modifier = Modifier,
) {
    // Only Tome pages (Continue Reading) join the comic-cover-$hash family: a comic isn't shown as
    // its own card elsewhere on this screen, so there's no risk of two live sources for one key.
    // SeriesPage hero pages stay keyless — the same series is simultaneously visible in the grid/
    // rail below, and two live sources for one key is undefined behavior (motion-grounding §1).
    val sharedElementKey =
        (page as? HeroPage.Tome)?.let { "comic-cover-${it.comic.comic.comicHash}" }

    Box(
        modifier =
            modifier
                .clip(YattaShapes.cover)
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val path = page.coverPath
        val imageModifier =
            Modifier.fillMaxSize().coverSharedElement(sharedElementKey, YattaShapes.cover)
        if (path != null) {
            AsyncImage(
                model = path,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = imageModifier,
            )
        } else {
            Box(imageModifier, contentAlignment = Alignment.Center) {
                Icon(
                    YattaIcons.Book,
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
                            .clip(RoundedCornerShape(50))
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

private fun fakeComic(index: Int) =
    Comic(
        id = index.toLong(),
        seriesId = 1L,
        fileUri = "",
        comicHash = "hash$index",
        format = "CBZ",
        pageCount = 100,
        coverThumbPath = null,
        title = "My Comic ${index + 1}",
        seriesName = "My Series",
        issueNumber = (index + 1).toFloat(),
        addedAt = 0L,
    )

private fun fakeProgress(page: Int) =
    ReadProgress(
        comicHash = "hash0",
        page = page,
        readingMode = ReadingMode.Single,
        direction = ReadingDirection.Ltr,
        fitMode = FitMode.Screen,
        completed = false,
        lastReadAt = 0L,
    )

private fun fakeSeries(index: Int) =
    Series(
        id = index.toLong(),
        libraryId = 1L,
        name = "Series ${index + 1}",
        coverThumbPath = null,
        readingDirection = ReadingDirection.Ltr,
        comicCount = 6,
        readingStatus = ReadingStatus.Unread,
    )

@Preview
@Composable
private fun HeroCarouselContinueReadingPreview() {
    YattaTheme {
        HeroCarousel(
            heroContent =
                HeroContent(
                    pages =
                        List(
                            3,
                        ) { HeroPage.Tome(ComicWithProgress(fakeComic(it), fakeProgress(45))) },
                    kind = HeroKind.ContinueReading,
                ),
            paletteCache = CoverPaletteCache(),
            onComicTap = {},
            onSeriesTap = {},
        )
    }
}

@Preview
@Composable
private fun HeroCarouselRecentlyAddedPreview() {
    YattaTheme {
        HeroCarousel(
            heroContent =
                HeroContent(
                    pages = List(3) { HeroPage.Tome(ComicWithProgress(fakeComic(it), null)) },
                    kind = HeroKind.RecentlyAdded,
                ),
            paletteCache = CoverPaletteCache(),
            onComicTap = {},
            onSeriesTap = {},
        )
    }
}

@Preview
@Composable
private fun HeroCarouselSeriesLibraryPreview() {
    YattaTheme {
        HeroCarousel(
            heroContent =
                HeroContent(
                    pages = List(3) { HeroPage.SeriesPage(fakeSeries(it)) },
                    kind = HeroKind.Library,
                ),
            paletteCache = CoverPaletteCache(),
            onComicTap = {},
            onSeriesTap = {},
        )
    }
}

@Preview
@Composable
private fun HeroCarouselSingleItemPreview() {
    YattaTheme {
        HeroCarousel(
            heroContent =
                HeroContent(
                    pages =
                        listOf(
                            HeroPage.Tome(ComicWithProgress(fakeComic(0), fakeProgress(12))),
                        ),
                    kind = HeroKind.ContinueReading,
                ),
            paletteCache = CoverPaletteCache(),
            onComicTap = {},
            onSeriesTap = {},
        )
    }
}

@Preview(widthDp = 840, heightDp = 420)
@Composable
private fun HeroCarouselTabletPreview() {
    YattaTheme {
        HeroCarousel(
            heroContent =
                HeroContent(
                    pages =
                        List(
                            3,
                        ) { HeroPage.Tome(ComicWithProgress(fakeComic(it), fakeProgress(45))) },
                    kind = HeroKind.ContinueReading,
                ),
            paletteCache = CoverPaletteCache(),
            onComicTap = {},
            onSeriesTap = {},
        )
    }
}
