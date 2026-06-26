package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.ui.theme.YattaTheme

private fun fakeComic(index: Int) =
    Comic(
        id = index.toLong(),
        seriesId = 1L,
        fileUri = "",
        comicHash = "hash$index",
        format = "CBZ",
        pageCount = 100,
        coverThumbPath = null,
        title = "Issue ${index + 1}",
        seriesName = "My Series",
        issueNumber = (index + 1).toFloat(),
        addedAt = 0L,
    )

/** Horizontal rail showing a titled row of compact cover cards. Hidden when [items] is empty. */
@Composable
fun CoverRail(
    title: String,
    items: List<ComicWithProgress>,
    onItemClick: (ComicWithProgress) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = title)
        LazyRow(
            contentPadding = PaddingValues(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(items, key = { it.comic.comicHash }) { cwp ->
                CoverCard(
                    coverPath = cwp.comic.coverThumbPath,
                    title = cwp.comic.title ?: cwp.comic.seriesName ?: "",
                    progressFraction = cwp.progressFraction,
                    overlayTitle = true,
                    onClick = { onItemClick(cwp) },
                    modifier = Modifier.width(132.dp),
                )
            }
        }
    }
}

@Preview
@Composable
private fun CoverRailPreview() {
    YattaTheme {
        CoverRail(
            title = "Continue Reading",
            items = List(5) { ComicWithProgress(fakeComic(it), null) },
            onItemClick = {},
        )
    }
}
