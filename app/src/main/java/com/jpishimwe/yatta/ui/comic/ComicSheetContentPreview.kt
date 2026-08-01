package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.model.Comic
import com.jpishimwe.yatta.model.ComicMetadata
import com.jpishimwe.yatta.model.ComicWithProgress
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.theme.YattaTheme

/**
 * [ComicSheetContent] renders in a `@Preview` directly (it's a plain composable, not a platform
 * sheet) — the testable-composable pattern this app's style guide asks for. `GlassSheet`'s own
 * material needs a real [com.jpishimwe.yatta.ui.designsystem.GlassModalHost] though, so these stand
 * in a plain dark background rather than the live-glass fill, matching `YattaActionSheetPreview`.
 *
 * `internal`, not `private`: the hand-written Roborazzi goldens in `roborazzi/ComicSheetGoldenTest
 * .kt` (test-layer-plan.md Task 1) reuse these three builders rather than inventing parallel test
 * data, matching the existing `internal` convention in `ui/library/PreviewFixtures.kt`.
 */
internal fun fakeComic() =
    Comic(
        id = 1L,
        seriesId = 1L,
        fileUri = "content://a/Claymore/Vol%2003.cbz",
        comicHash = "hash-3",
        format = "CBZ",
        pageCount = 182,
        coverThumbPath = null,
        title = "Claymore Vol. 03",
        seriesName = "Claymore",
        issueNumber = 3f,
        addedAt = 0L,
    )

internal fun fakeMetadata() =
    ComicMetadata(
        pageCount = 182,
        summary =
            "It is the Middle Ages, and the remnants of mankind are plagued by paranoia and death.",
        writer = "Norihiro Yagi",
        penciller = "Norihiro Yagi",
        genre = "Action, Dark Fantasy",
        publisher = "VIZ Media",
        year = 2006,
        readingDirection = ReadingDirection.Rtl,
    )

internal fun fakeLoadedState(
    mode: ComicSheetMode = ComicSheetMode.View,
    metadata: ComicMetadata? = fakeMetadata(),
) = ComicSheetUiState.Loaded(
    cwp = ComicWithProgress(fakeComic(), null),
    seriesName = "Claymore",
    metadata = metadata,
    isConvertible = false,
    mode = mode,
    form =
        ComicMetadataForm(
            title = "Claymore Vol. 03",
            series = "Claymore",
            issueNumber = "3",
            volume = "3",
            summary = metadata?.summary.orEmpty(),
            writer = metadata?.writer.orEmpty(),
            genre = metadata?.genre.orEmpty(),
            readingDirection = ReadingDirection.Rtl,
        ),
    formSnapshot =
        if (mode == ComicSheetMode.Edit) ComicMetadataForm(title = "Claymore Vol. 03") else null,
    fetchedValues = mapOf(MetadataField.Series to "Claymore", MetadataField.Genre to "Action"),
)

@Preview
@Composable
private fun ComicSheetContentViewPreview() {
    YattaTheme {
        ComicSheetContent(
            uiState = fakeLoadedState(mode = ComicSheetMode.View),
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}

@Preview
@Composable
private fun ComicSheetContentEditPreview() {
    YattaTheme {
        ComicSheetContent(
            uiState = fakeLoadedState(mode = ComicSheetMode.Edit),
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}

@Preview
@Composable
private fun ComicSheetContentLoadingPreview() {
    YattaTheme {
        ComicSheetContent(
            uiState = ComicSheetUiState.Loading,
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}

@Preview
@Composable
private fun ComicSheetContentErrorPreview() {
    YattaTheme {
        ComicSheetContent(
            uiState = ComicSheetUiState.Error,
            onEvent = {},
            onDismiss = {},
            paletteCache = CoverPaletteCache(),
            modifier = Modifier.fillMaxSize().background(Color(0xFF1A1B1F)),
        )
    }
}
