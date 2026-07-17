package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.ui.theme.YattaTheme

/** Small enough to leave the title its line, large enough to recognise the art. */
private val SheetCoverWidth = 40.dp

/**
 * The object's art in a [YattaActionSheet] header — the cover the sheet is *about*.
 *
 * Worth the pixels because these sheets open over a grid of near-identical spines: without it, a
 * long-press on Claymore vol. 6 produces a panel that looks exactly like a long-press on vol. 7.
 *
 * Falls back to a bare `surfaceVariant` plate when [path] is null rather than an icon — a scan that
 * has not produced a thumbnail yet is a blank, not an error, and the title already says what this is.
 */
@Composable
fun SheetCover(
    path: String?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .width(SheetCoverWidth)
                .aspectRatio(2f / 3f)
                .clip(YattaShapes.cover)
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (path != null) {
            AsyncImage(
                model = path,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview
@Composable
private fun SheetCoverPreview() {
    YattaTheme {
        SheetCover(path = null)
    }
}
