package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Returns a seed [Color] extracted from the cover thumbnail at [coverPath], or the theme primary
 * while loading or if extraction fails. Backed by [CoverPaletteCache] so each path is analyzed
 * at most once per process.
 */
@Composable
fun rememberCoverSeedColor(
    coverPath: String?,
    paletteCache: CoverPaletteCache,
): Color {
    val fallback = MaterialTheme.colorScheme.primary
    var color by remember(coverPath) { mutableStateOf(fallback) }

    LaunchedEffect(coverPath, paletteCache) {
        if (coverPath != null) {
            val extracted = paletteCache.seedColorFor(coverPath)
            if (extracted != null) color = extracted
        }
    }

    return color
}
