package com.jpishimwe.yatta.ui.metadata

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun MetadataMatchScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MetadataMatchViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Write-back runs in the background (MetadataWriteWorker); pop back to SeriesDetail so its
    // progress banner (reusing the scan-progress pattern) is what the user sees next.
    LaunchedEffect(viewModel.writeBackStarted) {
        viewModel.writeBackStarted.collect { onBack() }
    }

    MetadataMatchScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBack = onBack,
        modifier = modifier,
    )
}
