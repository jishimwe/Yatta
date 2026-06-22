package com.jpishimwe.yatta.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.reader.PageResult
import me.saket.telephoto.subsamplingimage.SubSamplingImage
import me.saket.telephoto.subsamplingimage.rememberSubSamplingImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable

/**
 * One full-bleed reader page. Loads its [PageResult] off-thread via [loadPage] (keyed by [index] and
 * a retry counter), then renders a tile-decoded [SubSamplingImage] — pinch and double-tap zoom and
 * tap-to-toggle chrome come from telephoto's `zoomable` modifier. A [PageResult.Failed] page shows a
 * retry tile instead of an image; the pager keeps working past it.
 */
@Composable
fun ReaderPage(
    index: Int,
    loadPage: suspend (Int) -> PageResult,
    onToggleChrome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var retryKey by remember(index) { mutableIntStateOf(0) }
    val result by produceState<PageResult?>(initialValue = null, index, retryKey) {
        value = null
        value = loadPage(index)
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when (val current = result) {
            null -> CircularProgressIndicator()
            is PageResult.Image ->
                PageImageSurface(
                    page = current.page,
                    onToggleChrome = onToggleChrome,
                )

            is PageResult.Failed -> PageErrorTile(onRetry = { retryKey++ })
        }
    }
}

@Composable
private fun PageImageSurface(
    page: com.jpishimwe.yatta.model.PageImage,
    onToggleChrome: () -> Unit,
) {
    val zoomableState = rememberZoomableState()
    val imageState = rememberSubSamplingImageState(page.source, zoomableState)
    SubSamplingImage(
        state = imageState,
        contentDescription =
            stringResource(R.string.reader_page_content_description, page.index + 1),
        modifier =
            Modifier
                .fillMaxSize()
                .zoomable(state = zoomableState, onClick = { onToggleChrome() }),
    )
}

@Composable
private fun PageErrorTile(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.reader_page_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = onRetry) {
            Text(stringResource(R.string.reader_retry))
        }
    }
}
