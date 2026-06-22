package com.jpishimwe.yatta.ui.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpishimwe.yatta.reader.ComicInput

/**
 * Stateful reader entry: hosts [ReaderViewModel], opens [input] once, and feeds the hoisted state
 * into the testable [ReaderScreenContent]. The actual UI lives in the content composable so it can
 * be tested without Hilt.
 */
@Composable
fun ReaderScreen(
    input: ComicInput,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ReaderViewModel = hiltViewModel(),
) {
    LaunchedEffect(input) {
        viewModel.onEvent(ReaderEvent.Open(input))
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()

    ReaderScreenContent(
        state = state,
        onEvent = viewModel::onEvent,
        loadPage = viewModel::loadPage,
        loadSpread = viewModel::loadSpread,
        onBack = onBack,
        modifier = modifier,
    )
}
