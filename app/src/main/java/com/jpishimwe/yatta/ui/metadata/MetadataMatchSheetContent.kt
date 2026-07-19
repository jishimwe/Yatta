package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.Series
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.SheetCover
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton

/** A ceiling, not a target (task 27) — matches [com.jpishimwe.yatta.ui.comic.ComicSheetContent]'s
 * own 92%. */
private const val MATCH_SHEET_MAX_HEIGHT_FRACTION = 0.92f
private const val SEARCH_SKELETON_COUNT = 3

/**
 * The "Find metadata" search step, as a sheet over series detail rather than a nav destination —
 * finishing what [[polish-13-metadata-edit-sheet-design]] started, since this was the last metadata
 * screen standing. The series stays visible behind the scrim, which is the point: matching is a
 * thing you do *to* the series in front of you, not a place you travel to.
 *
 * Identity header (task 29): [localSeries] is the *local* library series this flow is about — not
 * [MetadataMatchUiState.Review.series], the remote MangaDex result, which doesn't exist yet at the
 * search step. `leading` is its cover; `supporting` states its volume count and whether it has ever
 * been matched, reusing the same facts/strings the library grid's own cover-actions header shows.
 *
 * Takes only [MetadataMatchUiState.Search]. Picking a result moves the flow to
 * [MetadataMatchUiState.Review], at which point this sheet is gone and the grid behind it *becomes*
 * the review — see [MatchModeCoverCard]. `rememberMatchMode` is what decides which of the two is on
 * screen.
 */
@Composable
fun MetadataMatchSheetContent(
    uiState: MetadataMatchUiState.Search,
    localSeries: Series?,
    onEvent: (MetadataMatchEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    YattaActionSheet(
        title = stringResource(R.string.metadata_match_title_search),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
        maxHeightFraction = MATCH_SHEET_MAX_HEIGHT_FRACTION,
        leading = {
            SheetCover(path = localSeries?.coverThumbPath, modifier = Modifier.width(40.dp))
        },
        supporting = {
            if (localSeries != null) {
                val countText =
                    LocalResources.current.getQuantityString(
                        R.plurals.library_volume_count_badge,
                        localSeries.comicCount,
                        localSeries.comicCount,
                    )
                val matchedRes =
                    if (localSeries.matched) {
                        R.string.series_info_matched
                    } else {
                        R.string.series_info_unmatched
                    }
                Text(
                    text = "$countText · ${stringResource(matchedRes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                )
            }
        },
    ) {
        MetadataSearchBody(
            state = uiState,
            onEvent = onEvent,
            onDismiss = onDismiss,
            modifier = Modifier.weight(1f, fill = false),
        )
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
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.lg)) {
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
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    repeat(SEARCH_SKELETON_COUNT) { MetadataSearchResultSkeleton() }
                }

            state.error != null ->
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.metadata_match_error, state.error),
                        textAlign = TextAlign.Center,
                        color = GlassErrorColor,
                        modifier = Modifier.padding(Spacing.lg),
                    )
                }

            state.results.isEmpty() && state.query.isNotBlank() ->
                Column(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(vertical = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(R.string.metadata_match_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = GlassContentColor,
                        )
                        Text(
                            stringResource(R.string.metadata_match_empty_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = GlassMutedColor,
                        )
                    }
                    // No persisted "declined" state (task 28) — a `series.match_declined` column is
                    // a schema change this content-only pass avoids; the match-review-diff plan
                    // already opens the series table and is the natural place to add one. This exit
                    // just leaves the flow, same as dismissing, but names the reason.
                    YattaTonalButton(
                        text = stringResource(R.string.metadata_match_no_match_action),
                        onClick = onDismiss,
                    )
                }

            else ->
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(bottom = Spacing.lg),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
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
