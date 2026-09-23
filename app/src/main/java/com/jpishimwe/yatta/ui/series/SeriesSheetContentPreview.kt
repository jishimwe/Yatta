package com.jpishimwe.yatta.ui.series

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.model.ReadingStatus
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.theme.YattaTheme

/** [SeriesSheetContent] renders in a `@Preview` directly, same pattern as
 * `ComicSheetContentPreview` — the testable-composable pattern this app's style guide asks for. */
private fun fakeReadSeries() =
    Series(
        id = 1L,
        libraryId = 1L,
        name = "Claymore",
        coverThumbPath = null,
        readingDirection = ReadingDirection.Ltr,
        comicCount = 27,
        completedCount = 27,
        readingStatus = ReadingStatus.Read,
        summary = "It is the Middle Ages, and the remnants of mankind are plagued by paranoia.",
    )

@Preview
@Composable
private fun SeriesSheetContentViewPreview() {
    YattaTheme {
        SeriesSheetContent(
            uiState = SeriesSheetUiState.Loaded(series = fakeReadSeries(), metadata = null),
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}

/** #81: the inline confirm strip revealed by "Mark series unread", before the tap that actually
 * resets progress — never recorded from this machine, see `CLAUDE.md`'s Roborazzi note. */
@Preview
@Composable
private fun SeriesSheetContentConfirmingMarkUnreadPreview() {
    YattaTheme {
        SeriesSheetContent(
            uiState =
                SeriesSheetUiState.Loaded(
                    series = fakeReadSeries(),
                    metadata = null,
                    isConfirmingMarkUnread = true,
                ),
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}

@Preview
@Composable
private fun SeriesSheetContentLoadingPreview() {
    YattaTheme {
        SeriesSheetContent(
            uiState = SeriesSheetUiState.Loading,
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}

@Preview
@Composable
private fun SeriesSheetContentErrorPreview() {
    YattaTheme {
        SeriesSheetContent(
            uiState = SeriesSheetUiState.Error,
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}
