package com.jpishimwe.yatta.ui.library

import android.net.Uri
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Book
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.LocalAnimatedVisibilityScope
import com.jpishimwe.yatta.ui.designsystem.LocalSharedTransitionScope
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.rememberCoverSeedColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreenContent(
    uiState: SeriesDetailUiState,
    onComicTap: (ComicWithProgress) -> Unit,
    onBack: () -> Unit,
    paletteCache: CoverPaletteCache,
    modifier: Modifier = Modifier,
) {
    val title = (uiState as? SeriesDetailUiState.Loaded)?.series?.name ?: ""

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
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

                val firstUnread =
                    comics.firstOrNull {
                        it.progress == null || (!it.progress.completed && it.progress.page == 0)
                    } ?: comics.firstOrNull { it.progress?.completed == false }
                        ?: comics.firstOrNull()

                // Cover-driven seed color for header gradient
                val seedColor =
                    rememberCoverSeedColor(
                        coverPath = series?.coverThumbPath,
                        paletteCache = paletteCache,
                    )

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                ) {
                    item {
                        SeriesHeader(
                            series = series,
                            firstUnread = firstUnread,
                            seedColor = seedColor,
                            onComicTap = onComicTap,
                        )
                    }
                    items(comics, key = { it.comic.id }) { cwp ->
                        ComicListItem(
                            comicWithProgress = cwp,
                            onClick = { onComicTap(cwp) },
                        )
                        HorizontalDivider(Modifier.padding(start = 72.dp))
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
    firstUnread: ComicWithProgress?,
    seedColor: Color,
    onComicTap: (ComicWithProgress) -> Unit,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedVisibilityScope = LocalAnimatedVisibilityScope.current
    val seriesId = series?.id

    Column {
        Box(
            modifier = Modifier.fillMaxWidth().height(280.dp),
        ) {
            // Tinted gradient background driven by cover palette
            Box(
                modifier =
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    seedColor.copy(alpha = 0.7f),
                                    seedColor.copy(alpha = 0.2f),
                                    Color.Transparent,
                                ),
                        ),
                    ),
            )

            val thumb = series?.coverThumbPath
            var imageModifier: Modifier = Modifier.fillMaxSize()

            // Series-cover shared element: grid → detail
            if (seriesId != null &&
                sharedTransitionScope != null &&
                animatedVisibilityScope != null
            ) {
                with(sharedTransitionScope) {
                    imageModifier =
                        imageModifier.sharedElement(
                            sharedContentState =
                                rememberSharedContentState(
                                    key = "series-cover-$seriesId",
                                ),
                            animatedVisibilityScope = animatedVisibilityScope,
                        )
                }
            }

            if (thumb != null) {
                AsyncImage(
                    model = thumb,
                    contentDescription = series.name,
                    contentScale = ContentScale.Fit,
                    modifier = imageModifier,
                )
            } else {
                Box(
                    modifier = imageModifier.background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Book,
                        contentDescription = null,
                        modifier = Modifier.size(72.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Column(Modifier.padding(Spacing.lg)) {
            Text(text = series?.name ?: "", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "${firstUnread?.let { it } ?: "0"} issues",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (firstUnread != null) {
                Spacer(Modifier.height(Spacing.md))
                Button(
                    onClick = { onComicTap(firstUnread) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (firstUnread.progress != null && firstUnread.progress.page > 0) {
                            "Continue Reading"
                        } else {
                            "Start Reading"
                        },
                    )
                }
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun ComicListItem(
    comicWithProgress: ComicWithProgress,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val comic = comicWithProgress.comic
    val fraction = comicWithProgress.progressFraction

    Row(
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (comic.coverThumbPath != null) {
                AsyncImage(
                    model = comic.coverThumbPath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    Icons.Default.Book,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(
                text =
                    comic.title ?: comic.seriesName?.let { "$it #${comic.issueNumber?.toInt()}" }
                        ?: "Issue ${comic.issueNumber?.toInt() ?: "?"}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (fraction > 0f) {
                Spacer(Modifier.height(Spacing.xs))
                LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

fun ComicWithProgress.toComicInput(): ComicInput {
    val uri = Uri.parse(comic.fileUri)
    return if (comic.format == "FOLDER") ComicInput.Folder(uri) else ComicInput.Archive(uri)
}
