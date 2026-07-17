package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * The "Find metadata" flow, as a sheet over series detail rather than a nav destination — finishing
 * what [[polish-13-metadata-edit-sheet-design]] started, since this was the last metadata screen
 * standing. The series stays visible behind the scrim, which is the point: matching is a thing you
 * do *to* the series in front of you, not a place you travel to.
 *
 * Uses the thin [YattaBottomSheet] container rather than `YattaActionSheet`, matching
 * [MetadataEditSheetContent]: this sheet owns its own header and is a form, not a list of actions.
 *
 * **[MetadataMatchUiState.Review] is hosted here only until match mode lands on the series-detail
 * grid.** Review is 27 rows about 27 covers that are already on screen behind this sheet; drawing it
 * in here is the arrangement the next task removes, kept working so this one ships on its own.
 */
@Composable
fun MetadataMatchSheetContent(
    uiState: MetadataMatchUiState,
    onEvent: (MetadataMatchEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YattaBottomSheet(onDismiss = onDismiss, modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
            MetadataMatchHeader(
                isReview = uiState is MetadataMatchUiState.Review,
                onBackToSearch = { onEvent(MetadataMatchEvent.BackToSearch) },
                onDismiss = onDismiss,
            )
            HorizontalDivider()

            when (uiState) {
                is MetadataMatchUiState.Search ->
                    MetadataSearchBody(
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
}

/**
 * Title, plus a back arrow that appears only in review.
 *
 * The screen this replaces gave one button both jobs — it popped the whole flow from search and
 * stepped back to search from review — so the only way out of review was the button that also meant
 * "leave". Here the two are separate: back returns to the results, × leaves the flow.
 */
@Composable
private fun MetadataMatchHeader(
    isReview: Boolean,
    onBackToSearch: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = Spacing.lg,
                    end = Spacing.sm,
                    top = Spacing.sm,
                    bottom = Spacing.sm,
                ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (isReview) {
            IconButton(onClick = onBackToSearch) {
                Icon(
                    YattaIcons.ArrowBack,
                    contentDescription = stringResource(R.string.metadata_match_back_to_search),
                )
            }
        }
        Text(
            text =
                stringResource(
                    if (isReview) {
                        R.string.metadata_match_title_review
                    } else {
                        R.string.metadata_match_title_search
                    },
                ),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDismiss) {
            Icon(
                YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_match_close),
            )
        }
    }
}

/**
 * The query field and its results.
 *
 * The field is a [YattaField], not the library's `FloatingGlassSearchField`: glass is chrome over
 * live art, and this is a field inside a sheet over a scrim ([[unified-controls-plan]]'s "one rule,
 * two materials"). The glass pill also hardcodes the library's own placeholder and its "%d series"
 * count chip, neither of which is true of a MangaDex search.
 */
@Composable
private fun MetadataSearchBody(
    state: MetadataMatchUiState.Search,
    onEvent: (MetadataMatchEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(horizontal = Spacing.lg)) {
        Spacer(Modifier.height(Spacing.md))
        YattaField(
            value = state.query,
            onValueChange = { onEvent(MetadataMatchEvent.QueryChanged(it)) },
            label = stringResource(R.string.metadata_match_search_label),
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
                    contentPadding = PaddingValues(bottom = Spacing.lg),
                    modifier = Modifier.fillMaxSize(),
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
