package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.SeriesMetadata
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.theme.YattaTheme

@Composable
fun MetadataMatchScreenContent(
    uiState: MetadataMatchUiState,
    onEvent: (MetadataMatchEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            FloatingGlassCircle(
                onClick = {
                    if (uiState is MetadataMatchUiState.Review) {
                        onEvent(MetadataMatchEvent.BackToSearch)
                    } else {
                        onBack()
                    }
                },
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
            Text(
                text =
                    stringResource(
                        if (uiState is MetadataMatchUiState.Review) {
                            R.string.metadata_match_title_review
                        } else {
                            R.string.metadata_match_title_search
                        },
                    ),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        when (uiState) {
            is MetadataMatchUiState.Search ->
                MetadataSearchContent(
                    state = uiState,
                    onEvent = onEvent,
                    modifier = Modifier.weight(1f),
                )
            is MetadataMatchUiState.Review ->
                MetadataMatchReviewContent(
                    state = uiState,
                    onEvent = onEvent,
                    modifier = Modifier.weight(1f),
                )
        }
    }
}

@Composable
private fun MetadataSearchContent(
    state: MetadataMatchUiState.Search,
    onEvent: (MetadataMatchEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(Spacing.lg)) {
        TextField(
            value = state.query,
            onValueChange = { onEvent(MetadataMatchEvent.QueryChanged(it)) },
            placeholder = { Text(stringResource(R.string.metadata_match_search_placeholder)) },
            singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onEvent(MetadataMatchEvent.Search) }),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Spacing.md))
        when {
            state.isSearching ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

            state.error != null ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.metadata_match_error, state.error),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(Spacing.lg),
                    )
                }

            state.results.isEmpty() && state.query.isNotBlank() ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.metadata_match_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            stringResource(R.string.metadata_match_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

            else ->
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    modifier = Modifier.fillMaxSize().padding(top = Spacing.md),
                ) {
                    items(state.results, key = { it.id }) { result ->
                        MetadataSearchResultCard(
                            result = result,
                            onClick = { onEvent(MetadataMatchEvent.ResultSelected(result)) },
                        )
                    }
                }
        }
    }
}

@Preview
@Composable
private fun MetadataMatchScreenContentSearchPreview() {
    YattaTheme {
        MetadataMatchScreenContent(
            uiState =
                MetadataMatchUiState.Search(
                    query = "Monster",
                    results =
                        listOf(
                            SeriesMetadata(
                                id = "1",
                                title = "Monster",
                                coverUrl = null,
                                year = 1994,
                                author = "Naoki Urasawa",
                                artist = "Naoki Urasawa",
                                status = "completed",
                                demographic = "seinen",
                                summary = "A gripping thriller about a doctor and a boy he saved.",
                            ),
                        ),
                ),
            onEvent = {},
            onBack = {},
        )
    }
}
