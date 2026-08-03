package com.jpishimwe.yatta.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.ui.designsystem.CoverPaletteCache
import com.jpishimwe.yatta.ui.designsystem.GlassModalHost
import com.jpishimwe.yatta.ui.theme.YattaTheme

@Preview
@Composable
private fun LibraryScreenContentLoadingPreview() {
    YattaTheme {
        LibraryScreenContent(
            uiState = LibraryUiState.Loading,
            paletteCache = CoverPaletteCache(),
            onSeriesTap = {},
            onComicTap = {},
            onAddLibraryRoot = {},
            onRescan = {},
            onSearchQueryChanged = {},
            onSeeAllRecentlyAdded = {},
        )
    }
}

@Preview
@Composable
private fun LibraryScreenContentEmptyPreview() {
    YattaTheme {
        // LibraryScreenContent reaches requireGlassModalController() (CoverCard's modalAnchor,
        // ComicSheet) during composition, so the preview must mirror the real composition root
        // (YattaNavHost) by wrapping in GlassModalHost — otherwise it throws instead of rendering.
        GlassModalHost {
            LibraryScreenContent(
                uiState = LibraryUiState.Empty,
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
    }
}

@Preview
@Composable
private fun LibraryScreenContentLoadedPreview() {
    YattaTheme {
        // See LibraryScreenContentEmptyPreview above for why GlassModalHost is required here.
        GlassModalHost {
            LibraryScreenContent(
                uiState = fakeLibraryUiStateLoaded(),
                paletteCache = CoverPaletteCache(),
                onSeriesTap = {},
                onComicTap = {},
                onAddLibraryRoot = {},
                onRescan = {},
                onSearchQueryChanged = {},
                onSeeAllRecentlyAdded = {},
            )
        }
    }
}
