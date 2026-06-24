package com.jpishimwe.yatta.ui.library

import android.net.Uri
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.reader.ComicInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreenContent(
    uiState: SeriesDetailUiState,
    onComicTap: (ComicInput) -> Unit,
    onBack: () -> Unit,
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
                        it.progress == null ||
                            (!it.progress.completed && it.progress.page == 0)
                    }
                        ?: comics.firstOrNull { it.progress?.completed == false }
                        ?: comics.firstOrNull()

                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                ) {
                    // Cover + series info header
                    item {
                        Column {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(240.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val thumb = series?.coverThumbPath
                                if (thumb != null) {
                                    AsyncImage(
                                        model = thumb,
                                        contentDescription = series.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        Icons.Default.Book,
                                        contentDescription = null,
                                        modifier = Modifier.size(72.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    text = series?.name ?: "",
                                    style = MaterialTheme.typography.headlineSmall,
                                )
                                Text(
                                    text = "${comics.size} issues",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (firstUnread != null) {
                                    Spacer(Modifier.height(12.dp))
                                    Button(
                                        onClick = { onComicTap(firstUnread.toInput()) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            if (firstUnread.progress != null &&
                                                firstUnread.progress.page > 0
                                            ) {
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

                    // Issue list
                    items(comics, key = { it.comic.id }) { comicWithProgress ->
                        ComicListItem(
                            comicWithProgress = comicWithProgress,
                            onClick = { onComicTap(comicWithProgress.toInput()) },
                        )
                        HorizontalDivider(Modifier.padding(start = 72.dp))
                    }
                }
            }
        }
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
        modifier = modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cover thumbnail
        Box(
            modifier = Modifier.size(48.dp),
            contentAlignment = Alignment.Center,
        ) {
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

        Spacer(Modifier.width(16.dp))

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
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private fun ComicWithProgress.toInput(): ComicInput {
    val uri = Uri.parse(comic.fileUri)
    return if (comic.format == "FOLDER") ComicInput.Folder(uri) else ComicInput.Archive(uri)
}
