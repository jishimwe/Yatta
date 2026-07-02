package com.jpishimwe.yatta.ui.library

import android.net.Uri
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ComicDisplayName
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.designsystem.CoverCard
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.CoverProgress
import com.jpishimwe.yatta.ui.designsystem.HeroBackdrop
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor
import com.jpishimwe.yatta.ui.designsystem.rememberHeroHeight
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * Selects the next read target for a series:
 * 1. Most-recently-read in-progress tome.
 * 2. First unread tome (in issue-number order).
 * 3. First tome (fallback when all are read).
 */
fun selectReadTarget(comics: List<ComicWithProgress>): ComicWithProgress? {
    if (comics.isEmpty()) return null

    // 1. Most-recently-read in-progress tome
    val inProgress =
        comics
            .filter { it.progress != null && !it.progress.completed && it.progress.page > 0 }
            .maxByOrNull { it.progress!!.lastReadAt }
    if (inProgress != null) return inProgress

    // 2. First unread tome (in issue-number order)
    val sortedComics =
        comics.sortedWith(
            compareBy<ComicWithProgress> {
                it.comic.issueNumber
            }.thenBy { it.comic.id },
        )
    val firstUnread =
        sortedComics.firstOrNull {
            val p = it.progress
            p == null || (p.page == 0 && !p.completed)
        }
    if (firstUnread != null) return firstUnread

    // 3. First tome
    return sortedComics.firstOrNull()
}

/**
 * Selects the featured comic for the series header: the in-progress tome (page > 0) with the most
 * recent [lastReadAt], falling back to the first tome. Returns null for an empty list.
 */
fun selectFeaturedComic(comics: List<ComicWithProgress>): ComicWithProgress? =
    selectReadTarget(comics)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreenContent(
    uiState: SeriesDetailUiState,
    onComicTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    paletteCache: CoverPaletteCache,
    modifier: Modifier = Modifier,
    onConvertToCbz: ((ComicWithProgress) -> Unit)? = null,
    onComicGridTap: (ComicWithProgress) -> Unit = {},
    onFindMetadata: (() -> Unit)? = null,
    onEditMetadata: ((ComicWithProgress) -> Unit)? = null,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.reader_back),
                        )
                    }
                },
                actions = {
                    if (onFindMetadata != null) {
                        IconButton(onClick = onFindMetadata) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = stringResource(R.string.metadata_find_action),
                            )
                        }
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                        titleContentColor = Color.White,
                        navigationIconContentColor = Color.White,
                    ),
            )
        },
    ) { innerPadding ->
        when (uiState) {
            SeriesDetailUiState.Loading ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

            is SeriesDetailUiState.Loaded -> {
                val series = uiState.series
                val comics = uiState.comics
                val featured = selectFeaturedComic(comics)
                val seedColor =
                    rememberCoverSeedColor(
                        coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath,
                        paletteCache = paletteCache,
                    )

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 168.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding =
                        PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            bottom = innerPadding.calculateBottomPadding() + Spacing.lg,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SeriesHeader(
                            series = series,
                            featured = featured,
                            seedColor = seedColor,
                            onComicTap = onComicTap,
                            topInset = innerPadding.calculateTopPadding(),
                        )
                    }
                    uiState.writeState?.let { writeState ->
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            MetadataWriteBanner(writeState)
                        }
                    }
                    items(comics, key = { it.comic.id }) { cwp ->
                        val isConvertible =
                            onConvertToCbz != null && cwp.comic.id in uiState.convertibleComicIds
                        if (isConvertible || onEditMetadata != null) {
                            ConvertibleCoverCard(
                                cwp = cwp,
                                seriesName = series?.name,
                                onTap = { onComicTap(cwp) },
                                onConvert =
                                    if (isConvertible) {
                                        (
                                            {
                                                onConvertToCbz!!(
                                                    cwp,
                                                )
                                            }
                                        )
                                    } else {
                                        null
                                    },
                                onEditMetadata = onEditMetadata?.let { { it(cwp) } },
                                onGridClick = { onComicGridTap(cwp) },
                            )
                        } else {
                            val badgeLabel =
                                if (cwp.comic.pageCount > 0) {
                                    LocalResources.current.getQuantityString(
                                        R.plurals.library_page_count_badge,
                                        cwp.comic.pageCount,
                                        cwp.comic.pageCount,
                                    )
                                } else {
                                    null
                                }
                            CoverCard(
                                coverPath = cwp.comic.coverThumbPath,
                                title = ComicDisplayName.label(cwp.comic, series?.name),
                                progressFraction = cwp.progressFraction,
                                overlayTitle = true,
                                badgeLabel = badgeLabel,
                                completed = cwp.progress?.completed == true,
                                onGridClick = { onComicGridTap(cwp) },
                                onClick = { onComicTap(cwp) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SeriesHeader(
    series: com.jpishimwe.yatta.model.Series?,
    featured: ComicWithProgress?,
    seedColor: androidx.compose.ui.graphics.Color,
    onComicTap: (ComicWithProgress) -> Unit,
    topInset: Dp = 0.dp,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val seriesId = series?.id
    val heroHeight = rememberHeroHeight()
    val coverWidth = (heroHeight - topInset) * (2f / 3f)
    val isInProgress = featured?.progress?.let { !it.completed && it.page > 0 } == true

    Column {
        Box(modifier = Modifier.fillMaxWidth().height(heroHeight)) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                HeroBackdrop(
                    coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath,
                    seedColor = seedColor,
                    modifier = Modifier.fillMaxSize(),
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xl),
                ) {
                    val coverPath = featured?.comic?.coverThumbPath ?: series?.coverThumbPath
                    var imageModifier: Modifier =
                        Modifier
                            .padding(top = topInset)
                            .fillMaxHeight()
                            .aspectRatio(2f / 3f)
                            .clip(YattaShapes.cover)
                            .background(MaterialTheme.colorScheme.surfaceVariant)

                    if (seriesId != null &&
                        sharedTransitionScope != null &&
                        animatedVisibilityScope != null
                    ) {
                        with(sharedTransitionScope) {
                            imageModifier =
                                imageModifier.sharedElement(
                                    sharedContentState =
                                        rememberSharedContentState(key = "series-cover-$seriesId"),
                                    animatedVisibilityScope = animatedVisibilityScope,
                                )
                        }
                    }

                    Box(modifier = imageModifier) {
                        if (coverPath != null) {
                            AsyncImage(
                                model = coverPath,
                                contentDescription = series?.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Book,
                                    contentDescription = null,
                                    modifier = Modifier.size(72.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Column(
                        modifier =
                            Modifier.weight(1f).padding(
                                top = topInset,
                                start = Spacing.md,
                                end = Spacing.lg,
                                bottom = Spacing.lg,
                            ),
                    ) {
                        val eyebrow =
                            if (isInProgress) {
                                stringResource(
                                    R.string.series_eyebrow_continue,
                                )
                            } else {
                                stringResource(R.string.series_eyebrow_default)
                            }
                        Text(
                            text = eyebrow,
                            style =
                                MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = HankenGrotesk,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.24.em,
                                    color = MaterialTheme.colorScheme.primary,
                                ),
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = series?.name ?: "",
                            style =
                                MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = BricolageGrotesque,
                                    color = Color.White,
                                ),
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        val count = series?.comicCount ?: 0
                        Text(
                            text =
                                LocalResources.current
                                    .getQuantityString(
                                        R.plurals.series_issue_count,
                                        count,
                                        count,
                                    ).let { issueCount ->
                                        series?.status?.let {
                                            "$issueCount · ${it.replaceFirstChar(
                                                Char::uppercase,
                                            )}"
                                        }
                                            ?: issueCount
                                    },
                            style =
                                MaterialTheme.typography.bodyMedium.copy(
                                    color = Color.White.copy(alpha = 0.75f),
                                ),
                        )
                        series?.summary?.let { summary ->
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text = summary,
                                style =
                                    MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.75f),
                                    ),
                                maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (featured != null) {
                    SeriesBottomStrip(
                        featured = featured,
                        isInProgress = isInProgress,
                        coverWidth = coverWidth,
                        onComicTap = onComicTap,
                        modifier = Modifier.align(Alignment.BottomStart),
                    )
                }
            }
        }

        HorizontalDivider()
    }
}

@Composable
private fun SeriesBottomStrip(
    featured: ComicWithProgress,
    isInProgress: Boolean,
    coverWidth: Dp,
    onComicTap: (ComicWithProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = coverWidth + Spacing.xl + Spacing.md)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.3f)),
                    ),
                ).padding(top = 20.dp, bottom = Spacing.md)
                .padding(end = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Button(
            onClick = { onComicTap(featured) },
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
            shape = RoundedCornerShape(50),
        ) {
            Text(
                if (isInProgress) {
                    stringResource(
                        R.string.series_featured_continue,
                    )
                } else {
                    stringResource(R.string.series_featured_start)
                },
                fontFamily = HankenGrotesk,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (isInProgress) {
            CoverProgress(fraction = featured.progressFraction, modifier = Modifier.weight(1f))
            Text(
                stringResource(
                    R.string.reader_page_indicator_short,
                    (featured.progress?.page ?: 0) + 1,
                    featured.comic.pageCount,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.75f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

fun ComicWithProgress.toComicInput(): ComicInput {
    val uri = Uri.parse(comic.fileUri)
    return if (comic.format == "FOLDER") ComicInput.Folder(uri) else ComicInput.Archive(uri)
}

/**
 * A [CoverCard] augmented with an overflow menu: "Convert to CBZ" (only for comics whose on-disk
 * format is still RAR4 / CB7 / CBT — confirmed by magic bytes in the ViewModel) and/or "Edit
 * metadata" (the manual editor, always available). A small overflow icon in the top-right corner
 * opens the menu; it only renders when at least one action is present.
 */
@Composable
private fun ConvertibleCoverCard(
    cwp: ComicWithProgress,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onConvert: (() -> Unit)? = null,
    onEditMetadata: (() -> Unit)? = null,
    onGridClick: (() -> Unit)? = null,
    seriesName: String? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val badgeLabel =
        if (cwp.comic.pageCount > 0) {
            LocalResources.current.getQuantityString(
                R.plurals.library_page_count_badge,
                cwp.comic.pageCount,
                cwp.comic.pageCount,
            )
        } else {
            null
        }
    val completed = cwp.progress?.completed == true

    Box(modifier = modifier) {
        CoverCard(
            coverPath = cwp.comic.coverThumbPath,
            title = ComicDisplayName.label(cwp.comic, seriesName),
            progressFraction = cwp.progressFraction,
            overlayTitle = true,
            badgeLabel = badgeLabel,
            completed = completed,
            onGridClick = onGridClick,
            onClick = onTap,
        )
        if (onConvert != null || onEditMetadata != null) {
            Box(modifier = Modifier.align(Alignment.TopEnd)) {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.convert_to_cbz),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (onConvert != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.convert_to_cbz)) },
                            onClick = {
                                menuExpanded = false
                                onConvert()
                            },
                        )
                    }
                    if (onEditMetadata != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.metadata_edit_action)) },
                            onClick = {
                                menuExpanded = false
                                onEditMetadata()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun SeriesDetailScreenContentLoadingPreview() {
    YattaTheme {
        SeriesDetailScreenContent(
            uiState = SeriesDetailUiState.Loading,
            onComicTap = {},
            onBack = {},
            paletteCache = CoverPaletteCache(),
        )
    }
}

@Preview
@Composable
private fun SeriesDetailScreenContentLoadedPreview() {
    YattaTheme {
        SeriesDetailScreenContent(
            uiState = fakeSeriesDetailUiStateLoaded(),
            onComicTap = {},
            onBack = {},
            paletteCache = CoverPaletteCache(),
        )
    }
}
