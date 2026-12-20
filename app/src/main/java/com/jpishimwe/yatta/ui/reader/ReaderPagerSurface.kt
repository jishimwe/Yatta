package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.ReadingMode
import com.jpishimwe.yatta.reader.PageResult
import dev.chrisbanes.haze.HazeState
import java.io.File

/**
 * The pager itself — one of [SinglePager]/[SpreadPager]/[WebtoonReader]/[ContinuousHorizontalReader]
 * depending on [ReaderUiState.Loaded.readingMode] — wrapped in the dismiss-gesture graphicsLayer
 * (scale/round/translate driven by [exitProgress]). Split out of [LoadedReader] so that composable
 * reads as chrome + wiring rather than a pager dispatch table.
 */
@Composable
internal fun ReaderPagerSurface(
    state: ReaderUiState.Loaded,
    onEvent: (ReaderEvent) -> Unit,
    loadPage: suspend (Int) -> PageResult,
    loadCropBounds: suspend (Int) -> CropBounds,
    loadSpread: suspend (Int, Int) -> PageResult,
    thumbnailFile: suspend (Int) -> File?,
    spreadLayout: List<SpreadSlot>?,
    hazeState: HazeState,
    gridExpanded: Boolean,
    onGridExpandedChange: (Boolean) -> Unit,
    seedColor: Color,
    reducedMotion: Boolean,
    exitProgress: Float,
) {
    // Reader surface — graphicsLayer driven by exitProgress for the dismiss gesture.
    // As the reader is dragged or recedes via predictive back, the alpha of the black
    // background fades to reveal the live library/series screen composed beneath.
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // Deferred read: only this layer re-evaluates as the drag updates.
                    val ep = exitProgress
                    if (ep > 0f) {
                        // Track the finger 1:1 — ep is the downward drag as a fraction of
                        // screen height, so translationY == the actual distance dragged.
                        translationY = ep * size.height
                        val scale = lerp(1f, 0.92f, ep)
                        scaleX = scale
                        scaleY = scale
                        if (!reducedMotion) {
                            shape = RoundedCornerShape((lerp(0f, 24f, ep)).dp)
                            clip = true
                        }
                    }
                },
    ) {
        when (state.readingMode) {
            ReadingMode.Single ->
                SinglePager(
                    state = state,
                    onEvent = onEvent,
                    loadPage = loadPage,
                    loadCropBounds = loadCropBounds,
                    thumbnailFile = thumbnailFile,
                    hazeState = hazeState,
                    gridExpanded = gridExpanded,
                    onGridExpandedChange = onGridExpandedChange,
                    seedColor = seedColor,
                )
            ReadingMode.Spread ->
                SpreadPager(
                    state = state,
                    spreadLayout = spreadLayout,
                    onEvent = onEvent,
                    loadSpread = loadSpread,
                    thumbnailFile = thumbnailFile,
                    hazeState = hazeState,
                    gridExpanded = gridExpanded,
                    onGridExpandedChange = onGridExpandedChange,
                    seedColor = seedColor,
                )
            ReadingMode.WebtoonVertical ->
                WebtoonReader(
                    state = state,
                    onEvent = onEvent,
                    loadPage = loadPage,
                    loadCropBounds = loadCropBounds,
                    thumbnailFile = thumbnailFile,
                    hazeState = hazeState,
                    gridExpanded = gridExpanded,
                    onGridExpandedChange = onGridExpandedChange,
                    seedColor = seedColor,
                )
            ReadingMode.ContinuousHorizontal ->
                ContinuousHorizontalReader(
                    state = state,
                    onEvent = onEvent,
                    loadPage = loadPage,
                    loadCropBounds = loadCropBounds,
                    thumbnailFile = thumbnailFile,
                    hazeState = hazeState,
                    gridExpanded = gridExpanded,
                    onGridExpandedChange = onGridExpandedChange,
                    seedColor = seedColor,
                )
        }
    }
}
