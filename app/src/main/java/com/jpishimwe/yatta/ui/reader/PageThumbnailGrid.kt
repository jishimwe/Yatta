package com.jpishimwe.yatta.ui.reader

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import com.jpishimwe.yatta.ui.theme.HankenGrotesk
import java.io.File

@Composable
fun PageThumbnailGrid(
    pageCount: Int,
    currentPage: Int,
    thumbnailFile: suspend (Int) -> File?,
    comicKey: String,
    seedColor: Color,
    onSeekTo: (Int) -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    onCollapse: (() -> Unit)? = null,
    maxHeight: Dp? = null,
) {
    LaunchedEffect(currentPage) {
        if (currentPage >= 0) {
            gridState.scrollToItem(currentPage)
        }
    }

    Column(modifier = modifier) {
        if (onCollapse != null) {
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
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 80.dp),
            state = gridState,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .let {
                        if (maxHeight != null) it.heightIn(max = maxHeight) else it
                    }.padding(horizontal = 8.dp),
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
fun PageThumbnailCell(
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
                            fontFamily = HankenGrotesk,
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
