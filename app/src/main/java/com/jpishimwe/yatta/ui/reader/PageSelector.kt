package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import java.io.File

/**
 * Replaces the bare [Slider] bottom bar across all four reading modes. Collapsed: a slider with a
 * page indicator and an expand affordance. Expanded: a lazy thumbnail grid (Coil loads each page
 * file at small size — only visible cells decode, memory-bounded by Coil's LRU).
 *
 * Works entirely in **content-page** space: [currentPage] and [onSeekTo] are content indices. The
 * calling site maps spread slots before passing — see [SpreadPager].
 *
 * The grid can be driven externally via [expanded] / [onExpandedChange] (e.g., the drag-up gesture
 * in paged modes). Pass `null` for both to use the internal [rememberSaveable] toggle, which is the
 * default for webtoon mode and keeps the existing icon-driven behaviour.
 */
@Composable
fun PageSelector(
    pageCount: Int,
    currentPage: Int,
    onSeekTo: (Int) -> Unit,
    thumbnailFile: suspend (Int) -> File?,
    chromeVisible: Boolean,
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    expanded: Boolean? = null,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    comicKey: String = "",
) {
    val internalExpanded = rememberSaveable { mutableStateOf(false) }
    val isExpanded = expanded ?: internalExpanded.value
    val setExpanded: (Boolean) -> Unit = { v ->
        if (expanded != null) onExpandedChange?.invoke(v) else internalExpanded.value = v
    }

    val gridState = rememberLazyGridState()
    LaunchedEffect(isExpanded, currentPage) {
        if (isExpanded) gridState.scrollToItem(currentPage.coerceAtLeast(0))
    }

    androidx.compose.animation.AnimatedVisibility(
        visible = chromeVisible && pageCount > 1,
        enter =
            fadeIn(tween(150)) +
                androidx.compose.animation.slideInVertically(
                    androidx.compose.animation.core
                        .spring(stiffness = 400f),
                ) { it },
        exit =
            fadeOut(tween(150)) +
                androidx.compose.animation.slideOutVertically(
                    androidx.compose.animation.core
                        .spring(stiffness = 400f),
                ) { it },
        modifier = modifier.fillMaxWidth(),
    ) {
        ReaderControlSurface(hazeState = hazeState) {
            AnimatedContent(
                targetState = isExpanded,
                transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(150)) },
                label = "page-selector",
            ) { gridExpanded ->
                if (gridExpanded) {
                    ExpandedGrid(
                        pageCount = pageCount,
                        currentPage = currentPage,
                        gridState = gridState,
                        thumbnailFile = thumbnailFile,
                        comicKey = comicKey,
                        onSeekTo = { page ->
                            onSeekTo(page)
                            setExpanded(false)
                        },
                        onCollapse = { setExpanded(false) },
                    )
                } else {
                    CollapsedSlider(
                        pageCount = pageCount,
                        currentPage = currentPage,
                        onSeekTo = onSeekTo,
                        onExpand = { setExpanded(true) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsedSlider(
    pageCount: Int,
    currentPage: Int,
    onSeekTo: (Int) -> Unit,
    onExpand: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.reader_page_indicator, currentPage + 1, pageCount),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.padding(start = 8.dp),
        )
        Slider(
            value = currentPage.toFloat(),
            onValueChange = { onSeekTo(it.toInt()) },
            valueRange = 0f..(pageCount - 1).toFloat(),
            steps = (pageCount - 2).coerceAtLeast(0),
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        IconButton(onClick = onExpand) {
            Icon(
                imageVector = Icons.Filled.GridView,
                contentDescription = stringResource(R.string.reader_page_grid_open),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun ExpandedGrid(
    pageCount: Int,
    currentPage: Int,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    thumbnailFile: suspend (Int) -> File?,
    comicKey: String,
    onSeekTo: (Int) -> Unit,
    onCollapse: () -> Unit,
) {
    val maxGridHeightDp = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.reader_page_grid_title),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White,
            )
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.reader_page_grid_close),
                    tint = Color.White,
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 80.dp),
            state = gridState,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxGridHeightDp)
                    .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items(count = pageCount, key = { it }) { index ->
                PageThumbnailCell(
                    index = index,
                    isCurrent = index == currentPage,
                    thumbnailFile = thumbnailFile,
                    comicKey = comicKey,
                    onTap = { onSeekTo(index) },
                )
            }
        }
    }
}

@Composable
private fun PageThumbnailCell(
    index: Int,
    isCurrent: Boolean,
    thumbnailFile: suspend (Int) -> File?,
    comicKey: String,
    onTap: () -> Unit,
) {
    val file by produceState<File?>(initialValue = null, comicKey, index) {
        value = thumbnailFile(index)
    }

    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier =
            Modifier
                .aspectRatio(2f / 3f)
                .clip(shape)
                .then(
                    if (isCurrent) {
                        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
                    } else {
                        Modifier
                    },
                ).background(Color.DarkGray)
                .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            val context = LocalContext.current
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(context)
                        .data(file)
                        .size(THUMB_TARGET_PX)
                        .build(),
                contentDescription =
                    stringResource(
                        R.string.reader_page_content_description,
                        index + 1,
                    ),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(80.dp, 120.dp),
            )
        } else {
            Text(
                text = "${index + 1}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
            )
        }
    }
}

@Preview
@Composable
private fun PageSelectorCollapsedPreview() {
    YattaTheme {
        PageSelector(
            pageCount = 24,
            currentPage = 4,
            onSeekTo = {},
            thumbnailFile = { null },
            chromeVisible = true,
            hazeState = remember { HazeState() },
        )
    }
}
