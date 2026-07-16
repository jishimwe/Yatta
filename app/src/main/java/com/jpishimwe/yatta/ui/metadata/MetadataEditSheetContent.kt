package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaBottomSheet
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton

/**
 * A near-full-height sheet over [MetadataEditForm]'s ten fields, grouped into [IdentitySection] /
 * [CreditsSection] / [ReadingSection]. Opened inline from `SeriesDetailScreen` via
 * [MetadataEditSheet] — see that file for the ViewModel wiring.
 *
 * Uses the thin [YattaBottomSheet] container rather than [YattaActionSheet]: this sheet owns its own
 * header ([MetadataEditHeader]'s cover thumbnail + close) and applies its own bottom insets on the
 * action row, so it takes only the shared material and shape.
 */
@Composable
fun MetadataEditSheetContent(
    uiState: MetadataEditUiState,
    onEvent: (MetadataEditEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    YattaBottomSheet(onDismiss = onDismiss, modifier = modifier) {
        when (uiState) {
            MetadataEditUiState.Loading ->
                Box(
                    Modifier.fillMaxWidth().height(240.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

            MetadataEditUiState.Error ->
                Box(
                    Modifier.fillMaxWidth().height(240.dp).padding(Spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.metadata_edit_load_failed),
                        textAlign = TextAlign.Center,
                    )
                }

            is MetadataEditUiState.Loaded ->
                MetadataEditSheetBody(
                    state = uiState,
                    onEvent = onEvent,
                    onDismiss = onDismiss,
                )
        }
    }
}

@Composable
private fun MetadataEditSheetBody(
    state: MetadataEditUiState.Loaded,
    onEvent: (MetadataEditEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.92f)) {
        MetadataEditHeader(state = state, onDismiss = onDismiss)
        HorizontalDivider()

        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg),
        ) {
            IdentitySection(
                form = state.form,
                onFieldChanged = { field, value ->
                    onEvent(MetadataEditEvent.FieldChanged(field, value))
                },
            )
            CreditsSection(
                form = state.form,
                onFieldChanged = { field, value ->
                    onEvent(MetadataEditEvent.FieldChanged(field, value))
                },
            )
            ReadingSection(
                direction = state.form.readingDirection,
                onDirectionSelected = { onEvent(MetadataEditEvent.ReadingDirectionSelected(it)) },
                modifier = Modifier.padding(bottom = Spacing.lg),
            )
        }

        state.error?.let { error ->
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        }

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            horizontalArrangement = Arrangement.End,
        ) {
            YattaTextButton(
                text = stringResource(R.string.metadata_edit_cancel),
                onClick = onDismiss,
                enabled = !state.isSaving,
            )
            Spacer(Modifier.width(Spacing.sm))
            YattaPrimaryButton(
                text = stringResource(R.string.metadata_edit_save),
                onClick = { onEvent(MetadataEditEvent.Save) },
                enabled = !state.isSaving,
            )
        }
    }
}

@Composable
private fun MetadataEditHeader(
    state: MetadataEditUiState.Loaded,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Box(
            modifier =
                Modifier
                    .width(40.dp)
                    .aspectRatio(2f / 3f)
                    .clip(YattaShapes.cover)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            state.comic.coverThumbPath?.let { coverPath ->
                AsyncImage(
                    model = coverPath,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = state.form.title.ifBlank { stringResource(R.string.metadata_edit_title) },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.form.series.isNotBlank()) {
                Text(
                    text = state.form.series,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
            )
        }
    }
}
