package com.jpishimwe.yatta.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.ui.designsystem.LocalHazeState
import com.jpishimwe.yatta.ui.designsystem.YattaTransitions
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState
import java.io.File

/**
 * Replaces the bare bottom bar across all four reading modes. Collapsed: a custom [PageTracker]
 * with LTR/RTL support and horizontal/vertical rails. Expanded: a lazy thumbnail grid.
 *
 * Works entirely in **content-page** space: [currentPage] and [onSeekTo] are content indices.
 *
 * [hazeState] defaults to [LocalHazeState] — the reader screen's own ambient backdrop — so
 * [SinglePager]/`SpreadPager`/`WebtoonReader`/`ContinuousHorizontalReader` no longer need to thread
 * it through explicitly on top of the `hazeSource` marking they already own.
 */
@Composable
fun PageSelector(
    pageCount: Int,
    currentPage: Int,
    onSeekTo: (Int) -> Unit,
    thumbnailFile: suspend (Int) -> File?,
    chromeVisible: Boolean,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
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

    AnimatedVisibility(
        visible = chromeVisible && pageCount > 1,
        enter = YattaTransitions.chromeIn { it },
        exit = YattaTransitions.chromeOut { it },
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
                        PageThumbnailGrid(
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
                            maxHeight = (LocalConfiguration.current.screenHeightDp * 0.45f).dp,
                            direction = direction,
                            modifier =
                                Modifier.pageGridKeyboard(
                                    onCollapse = { setExpanded(false) },
                                ),
                        )
                    }
                } else {
                    null
                },
        )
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
