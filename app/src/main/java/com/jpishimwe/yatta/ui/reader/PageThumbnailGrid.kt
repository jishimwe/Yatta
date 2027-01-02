package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.reader.decode.THUMB_TARGET_PX
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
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
    direction: ReadingDirection = ReadingDirection.Ltr,
) {
    // Owns the current-page cell's focus: opening the grid should land keyboard/DPad focus on the
    // cell showing "NOW", not on this Column (#22 — that wrapper-focus bug is exactly what left
    // arrow-key traversal unable to move and, downstream, what left `Escape` unreachable once
    // traversal cleared focus entirely — #43).
    val currentCellFocusRequester = remember { FocusRequester() }
    LaunchedEffect(currentPage) {
        if (currentPage >= 0) {
            gridState.scrollToItem(currentPage)
            // The current-page cell is lazily composed; requesting focus before its
            // Modifier.focusRequester has attached throws. A frame after the scroll settles is
            // enough for the newly-visible item to compose and attach — runCatching covers the
            // remaining edge cases (a 0-page grid, the grid collapsing again inside this frame).
            withFrameNanos {}
            runCatching { currentCellFocusRequester.requestFocus() }
        }
    }

    Column(modifier = modifier) {
        if (onCollapse != null) {
            Row(
                modifier =
                    Modifier.fillMaxWidth().padding(
                        horizontal = Spacing.sm,
                        vertical = Spacing.xs,
                    ),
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
                        imageVector = YattaIcons.Close,
                        contentDescription = stringResource(R.string.reader_page_grid_close),
                        tint = Color.White,
                    )
                }
            }
        }

        val gridLayoutDirection =
            if (direction == ReadingDirection.Rtl) {
                LayoutDirection.Rtl
            } else {
                LocalLayoutDirection.current
            }
        CompositionLocalProvider(LocalLayoutDirection provides gridLayoutDirection) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 80.dp),
                state = gridState,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .let {
                            if (maxHeight != null) it.heightIn(max = maxHeight) else it
                        }.padding(horizontal = Spacing.sm)
                        // Lets directional (arrow-key/DPad) focus search treat the cells as a
                        // traversable group instead of stopping at this lazily-composed container (#22).
                        .focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                items(count = pageCount, key = { it }) { index ->
                    PageThumbnailCell(
                        index = index,
                        isCurrent = index == currentPage,
                        thumbnailFile = thumbnailFile,
                        comicKey = comicKey,
                        onTap = { onSeekTo(index) },
                        seedColor = seedColor,
                        focusRequester =
                            if (index ==
                                currentPage
                            ) {
                                currentCellFocusRequester
                            } else {
                                null
                            },
                    )
                }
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
    focusRequester: FocusRequester? = null,
) {
    val currentThumbnailFile by rememberUpdatedState(thumbnailFile)
    val file by produceState<File?>(initialValue = null, comicKey, index) {
        value = currentThumbnailFile(index)
    }

    // An explicit, always-on focus target — deliberately *not* the focus node `clickable` installs
    // internally below, which is `Focusability.SystemDefined` and refuses `requestFocus()` while the
    // ambient input mode is Touch (exactly the state right after the swipe-up gesture that opens
    // this grid). `Modifier.focusable()` defaults to `Focusability.Always`, which is what lets the
    // initial auto-focus below, and native arrow-key/DPad 2D search, land here regardless of how the
    // grid was opened — the same reason `pageGridKeyboard`'s plain `.focusable()` reliably grabs
    // focus in the same circumstance.
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()

    val shape = YattaShapes.chip
    // Keyboard/DPad focus takes visual priority over the static "current page" ring — same
    // treatment, but the theme's primary color rather than the cover-seeded one, so a keyboard user
    // can always tell where focus is even on the page already marked NOW below.
    val borderColor =
        when {
            isFocused -> MaterialTheme.colorScheme.primary
            isCurrent -> seedColor
            else -> null
        }

    Box(
        modifier =
            Modifier
                .aspectRatio(2f / 3f)
                .clip(shape)
                .then(
                    if (focusRequester !=
                        null
                    ) {
                        Modifier.focusRequester(focusRequester)
                    } else {
                        Modifier
                    },
                ).focusable(interactionSource = interactionSource)
                .then(
                    if (borderColor != null) {
                        Modifier.border(2.5.dp, borderColor, shape)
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
