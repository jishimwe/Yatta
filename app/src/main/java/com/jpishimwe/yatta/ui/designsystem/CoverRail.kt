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
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.model.ComicWithProgress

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
