package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CropBounds
import com.jpishimwe.yatta.model.FitMode
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.needsRenderEffect
import com.jpishimwe.yatta.model.resolveForSize
import com.jpishimwe.yatta.model.shouldApplyRenderEffect
import com.jpishimwe.yatta.model.toColorFilter
import com.jpishimwe.yatta.reader.PageResult
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton
import kotlinx.coroutines.launch
import me.saket.telephoto.subsamplingimage.SubSamplingImage
import me.saket.telephoto.subsamplingimage.rememberSubSamplingImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import kotlin.math.abs

/**
 * One full-bleed reader page (single-page and spread pager). Loads its [PageResult] off-thread via
 * [loadPage] (keyed by [index] and a retry counter), then renders a tile-decoded [SubSamplingImage]
 * with pinch / double-tap zoom from telephoto. A [PageResult.Failed] page shows a retry tile; paging
 * past it keeps working because each page loads independently.
 */
@Composable
fun ReaderPage(
    index: Int,
    fitMode: FitMode,
    loadPage: suspend (Int) -> PageResult,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
    filterSpec: PageFilterSpec = PageFilterSpec.None,
    loadCropBounds: suspend (Int) -> CropBounds = { CropBounds.Full },
    isScrolling: () -> Boolean = { false },
) {
    val currentLoadPage by rememberUpdatedState(loadPage)
    val currentLoadCropBounds by rememberUpdatedState(loadCropBounds)
    var retryKey by remember(index) { mutableIntStateOf(0) }
    val result by produceState<PageResult?>(initialValue = null, index, retryKey) {
        value = null
        value = currentLoadPage(index)
    }
    // Re-keyed on autoCrop so toggling it in the filter sheet re-resolves without a page turn. The
    // page renders un-cropped until this lands, then settles into the crop.
    val cropBounds by produceState(CropBounds.Full, index, filterSpec.autoCrop) {
        value = if (filterSpec.autoCrop) currentLoadCropBounds(index) else CropBounds.Full
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val current = result) {
            null -> CircularProgressIndicator()
            is PageResult.Image ->
                PageImageSurface(
                    page = current.page,
                    fitMode = fitMode,
                    onToggleChrome = onToggleChrome,
                    filterSpec = filterSpec,
                    cropBounds = cropBounds,
                    isScrolling = isScrolling,
                    modifier = Modifier.fillMaxSize(),
                )
            is PageResult.Failed -> PageErrorTile(onRetry = { retryKey++ })
        }
    }
}

/**
 * A spread page: stitches [leftIndex] and [rightIndex] via [loadSpread] into one zoom canvas.
 * Either index may be -1 (cover-alone or odd-count final page); [loadSpread] falls back to a single
 * page in that case, which is displayed centred.
 *
 * **Auto-crop deliberately does not apply here.** The stitched image's margins are not either
 * page's margins — the gutter between them is interior, not edge — so a box analysed for one page
 * would trim the wrong region of the composite. Cropping a spread needs its own analysis pass keyed
 * on the pair; until that exists, spreads read un-cropped, which is correct-but-unhelpful rather
 * than confidently wrong.
 */
@Composable
fun SpreadPage(
    leftIndex: Int,
    rightIndex: Int,
    fitMode: FitMode,
    loadSpread: suspend (Int, Int) -> PageResult,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
    filterSpec: PageFilterSpec = PageFilterSpec.None,
    isScrolling: () -> Boolean = { false },
) {
    val currentLoadSpread by rememberUpdatedState(loadSpread)
    var retryKey by remember(leftIndex, rightIndex) { mutableIntStateOf(0) }
    val result by produceState<PageResult?>(initialValue = null, leftIndex, rightIndex, retryKey) {
        value = null
        value = currentLoadSpread(leftIndex, rightIndex)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val current = result) {
            null -> CircularProgressIndicator()
            is PageResult.Image ->
                PageImageSurface(
                    page = current.page,
                    fitMode = fitMode,
                    onToggleChrome = onToggleChrome,
                    filterSpec = filterSpec,
                    isScrolling = isScrolling,
                    modifier = Modifier.fillMaxSize(),
                )
            is PageResult.Failed -> PageErrorTile(onRetry = { retryKey++ })
        }
    }
}

/**
 * One webtoon page: fills the column width and sizes height to the image's intrinsic aspect ratio
 * once loaded (falls back to [defaultHeight] while loading or if size is unknown).
 */
@Composable
fun WebtoonPage(
    index: Int,
    fitMode: FitMode,
    loadPage: suspend (Int) -> PageResult,
    onToggleChrome: () -> Unit,
    defaultHeight: Dp,
    modifier: Modifier = Modifier,
    filterSpec: PageFilterSpec = PageFilterSpec.None,
    loadCropBounds: suspend (Int) -> CropBounds = { CropBounds.Full },
    isScrolling: () -> Boolean = { false },
) {
    val currentLoadPage by rememberUpdatedState(loadPage)
    val currentLoadCropBounds by rememberUpdatedState(loadCropBounds)
    var retryKey by remember(index) { mutableIntStateOf(0) }
    val result by produceState<PageResult?>(initialValue = null, index, retryKey) {
        value = null
        value = currentLoadPage(index)
    }
    val cropBounds by produceState(CropBounds.Full, index, filterSpec.autoCrop) {
        value = if (filterSpec.autoCrop) currentLoadCropBounds(index) else CropBounds.Full
    }

    when (val current = result) {
        null ->
            Box(
                modifier = modifier.fillMaxWidth().height(defaultHeight),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

        is PageResult.Image -> {
            val intrinsic = current.page.intrinsicSize
            val pageModifier =
                if (intrinsic != null && intrinsic.height > 0) {
                    modifier
                        .fillMaxWidth()
                        .aspectRatio(intrinsic.width.toFloat() / intrinsic.height.toFloat())
                } else {
                    modifier.fillMaxWidth().height(defaultHeight)
                }
            PageImageSurface(
                page = current.page,
                fitMode = fitMode,
                onToggleChrome = onToggleChrome,
                filterSpec = filterSpec,
                cropBounds = cropBounds,
                isScrolling = isScrolling,
                modifier = pageModifier,
            )
        }

        is PageResult.Failed ->
            Box(
                modifier = modifier.fillMaxWidth().height(defaultHeight),
                contentAlignment = Alignment.Center,
            ) { PageErrorTile(onRetry = { retryKey++ }) }
    }
}

@Composable
internal fun PageImageSurface(
    page: com.jpishimwe.yatta.model.PageImage,
    fitMode: FitMode,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
    filterSpec: PageFilterSpec = PageFilterSpec.None,
    cropBounds: CropBounds = CropBounds.Full,
    isScrolling: () -> Boolean = { false },
) {
    val zoomableState = rememberZoomableState()
    // Auto-crop rides on telephoto's own scale/alignment rather than a graphicsLayer transform, so
    // the trimmed page is tile-decoded at the cropped resolution instead of being magnified after
    // decode — see CropTransform.kt. Both are reassigned on every composition (not just when a crop
    // is present) because zoomableState outlives cropBounds changing back to Full: an analysis that
    // returns a box, then a comic that doesn't want one, must reset cleanly.
    val baseScale = fitMode.toContentScale(page.intrinsicSize)
    zoomableState.contentScale =
        if (cropBounds.isFull) baseScale else CroppedContentScale(cropBounds, baseScale)
    zoomableState.contentAlignment =
        if (cropBounds.isFull) Alignment.Center else CropAlignment(cropBounds)
    val imageState = rememberSubSamplingImageState(page.source, zoomableState)

    val gestureState = LocalReaderGestureState.current
    val scope = rememberCoroutineScope()
    var pageCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    // Cross-axis detector: intercepts vertical drags in the Initial pass BEFORE telephoto's
    // Main-pass transform detector. Gated on paged mode AND zoom-fraction at min (unzoomed).
    val crossAxisModifier =
        if (gestureState != null && gestureState.isPagedMode) {
            Modifier.pointerInput(gestureState) {
                detectCrossAxisGesture(
                    enabled = { zoomableState.zoomFraction.let { it == null || it == 0f } },
                    // Synchronous: write progress straight to snapshot state (no per-event launch).
                    // [cumulativeY] is the net signed drag distance since DOWN (+down / -up).
                    onDrag = { cumulativeY ->
                        val screenH = size.height.toFloat().coerceAtLeast(1f)
                        gestureState.onVerticalDrag(cumulativeY / screenH)
                    },
                    onRelease = { velocityY ->
                        scope.launch { gestureState.onRelease(velocityY) }
                    },
                    onCancel = { gestureState.cancelDrag() },
                )
            }
        } else {
            Modifier
        }

    // Denoise/sharpen need a graphicsLayer RenderEffect — attached ONLY when actually needed,
    // never at identity, since an always-attached layer costs a render node per page even when
    // spec is None (phase5-remainder-plan §4.2). Colour-matrix filters never reach this path; they
    // go through SubSamplingImage's own colorFilter parameter below.
    val sharpenShader = LocalSharpenShader.current
    val spatialFilterModifier =
        if (filterSpec.needsRenderEffect()) {
            Modifier.graphicsLayer {
                renderEffect =
                    if (filterSpec.shouldApplyRenderEffect(isScrolling())) {
                        buildRenderEffect(filterSpec, size, sharpenShader)
                    } else {
                        null
                    }
            }
        } else {
            Modifier
        }

    SubSamplingImage(
        state = imageState,
        contentDescription =
            stringResource(R.string.reader_page_content_description, page.index + 1),
        // Per-tile, at draw time — never Modifier.graphicsLayer { colorFilter = ... }, which the
        // GraphicsLayerScope KDoc documents as forcing an offscreen compositing layer for the whole
        // page (phase5-remainder-plan D10). null for PageFilterSpec.None, so unfiltered reading
        // attaches no filter at all.
        colorFilter = filterSpec.toColorFilter(),
        modifier =
            modifier
                .then(crossAxisModifier)
                .then(spatialFilterModifier)
                // Macrobenchmark UI-tree anchor for the :baselineprofile generator's pinch-zoom step.
                .testTag("reader_page")
                .onGloballyPositioned { pageCoordinates = it }
                .zoomable(
                    state = zoomableState,
                    onClick = { onToggleChrome() },
                    onLongClick = { clickedAt ->
                        // Anchored to the touch point (anchored-modals plan, Stage 4 task 14) — a
                        // zero-size Rect at the finger's window position, not a tracked composable's
                        // bounds like every other anchor in this plan, since a page long-press has
                        // no persistent "row" to key off of.
                        val anchor =
                            pageCoordinates?.let { coordinates ->
                                ModalAnchor.Fixed(
                                    Rect(coordinates.localToWindow(clickedAt), Size.Zero),
                                )
                            }
                        gestureState?.showPageActions(page.index, anchor)
                    },
                ),
    )
}

/**
 * Suspend cross-axis (vertical) gesture detector run inside a [pointerInput] block.
 *
 * Uses [PointerEventPass.Initial] to pre-empt telephoto's Main-pass transform detector. When a
 * vertical drag is detected (Y slop exceeded and Y > X movement), MOVE events are consumed to
 * prevent telephoto from claiming them. A second-pointer arrival aborts the gesture.
 *
 * [enabled] is checked lazily — if false at DOWN time the whole gesture is skipped; if false
 * after slop the gesture is aborted silently (does not call [onCancel]).
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectCrossAxisGesture(
    enabled: () -> Boolean,
    onDrag: (Float) -> Unit,
    onRelease: (velocityY: Float) -> Unit,
    onCancel: () -> Unit,
) {
    awaitEachGesture {
        val down =
            awaitFirstDown(
                requireUnconsumed = false,
                pass = PointerEventPass.Initial,
            )
        if (!enabled()) return@awaitEachGesture

        var totalX = 0f
        var totalY = 0f
        var dragging = false
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            // Abort on multi-touch (pinch) — let telephoto handle it
            if (event.changes.size > 1) {
                if (dragging) onCancel()
                break
            }
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                if (dragging) onCancel()
                break
            }

            val delta = change.positionChange()
            totalX += delta.x
            totalY += delta.y

            if (!dragging) {
                val touchSlop = viewConfiguration.touchSlop
                if (abs(totalX) > touchSlop * 1.5f) break // horizontal — let pager handle it
                if (abs(totalY) > touchSlop && abs(totalY) > abs(totalX)) {
                    if (!enabled()) break // zoomed in since DOWN; abort silently
                    dragging = true
                }
            }

            if (dragging) {
                change.consume()
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                // Report cumulative net displacement, not the per-event delta: a finger lifting
                // off recoils a few px in the opposite direction, which must not wipe progress.
                onDrag(totalY)
            }

            if (!change.pressed) {
                if (dragging) {
                    val velocity = velocityTracker.calculateVelocity()
                    onRelease(velocity.y)
                }
                break
            }
        }
    }
}

/** Maps a [FitMode] to a telephoto [ContentScale]. Smart fit is resolved using [intrinsicSize]. */
fun FitMode.toContentScale(intrinsicSize: IntSize?): ContentScale =
    when (resolveForSize(intrinsicSize)) {
        FitMode.Width -> ContentScale.FillWidth
        FitMode.Height -> ContentScale.FillHeight
        FitMode.Screen -> ContentScale.Fit
        FitMode.Smart -> ContentScale.Fit // unreachable after resolve; Smart always resolves
    }

@Composable
internal fun PageErrorTile(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.padding(Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = stringResource(R.string.reader_page_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        YattaTonalButton(text = stringResource(R.string.reader_retry), onClick = onRetry)
    }
}
