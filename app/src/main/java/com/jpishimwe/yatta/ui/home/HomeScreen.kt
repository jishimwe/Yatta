package com.jpishimwe.yatta.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.ui.reader.ComicPicker

/**
 * Phase-1 launcher home: just the temporary [ComicPicker]. The real library home arrives in Phase 2.
 * A picked comic is handed up via [onComicPicked] for the navigation layer to route into the reader.
 */
@Composable
fun HomeScreen(
    onComicPicked: (ComicInput) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            ComicPicker(onPicked = onComicPicked)
        }
    }
}
