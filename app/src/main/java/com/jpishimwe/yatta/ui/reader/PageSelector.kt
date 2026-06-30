package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import java.io.File

/**
 * Replaces the bare bottom bar across all four reading modes. Collapsed: a custom [PageTracker]
 * with LTR/RTL support and horizontal/vertical rails. Expanded: a lazy thumbnail grid.
 *
 * Works entirely in **content-page** space: [currentPage] and [onSeekTo] are content indices.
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
    readingMode: ReadingMode = ReadingMode.Single,
    direction: ReadingDirection = ReadingDirection.Ltr,
    seedColor: Color = MaterialTheme.colorScheme.primary,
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
        modifier = modifier,
    ) {
        PageTracker(
            pageCount = pageCount,
            currentPage = currentPage,
            onSeekTo = onSeekTo,
            onExpand = { setExpanded(!isExpanded) },
            readingMode = readingMode,
            direction = direction,
            seedColor = seedColor,
            hazeState = hazeState,
            modifier = Modifier.fillMaxSize(),
            content =
                if (isExpanded) {
                    {
                        ExpandedGrid(
                            pageCount = pageCount,
                            currentPage = currentPage,
                            gridState = gridState,
                            thumbnailFile = thumbnailFile,
                            comicKey = comicKey,
                            seedColor = seedColor,
                            onSeekTo = { page ->
                                onSeekTo(page)
                                setExpanded(false)
                            },
                            onCollapse = { setExpanded(false) },
                        )
                    }
                } else {
                    null
                },
        )
    }
}

@Composable
private fun ExpandedGrid(
    pageCount: Int,
    currentPage: Int,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    thumbnailFile: suspend (Int) -> File?,
    comicKey: String,
    seedColor: Color,
    onSeekTo: (Int) -> Unit,
    onCollapse: () -> Unit,
) {
    val maxGridHeightDp = (LocalConfiguration.current.screenHeightDp * 0.45f).dp
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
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
                    seedColor = seedColor,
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
    seedColor: Color,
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
                        Modifier.border(2.5.dp, seedColor, shape)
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

        if (isCurrent) {
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.6f))
                        .padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.reader_pages_now),
                    style =
                        MaterialTheme.typography.labelSmall.copy(
                            fontFamily = com.jpishimwe.yatta.ui.theme.HankenGrotesk,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            letterSpacing = 0.5.sp,
                        ),
                    color = seedColor,
                )
            }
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
