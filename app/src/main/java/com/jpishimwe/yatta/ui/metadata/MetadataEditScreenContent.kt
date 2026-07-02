package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.Spacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetadataEditScreenContent(
    uiState: MetadataEditUiState,
    onEvent: (MetadataEditEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.metadata_edit_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.reader_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        when (uiState) {
            MetadataEditUiState.Loading ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }

            MetadataEditUiState.Error ->
                Box(
                    Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.metadata_edit_load_failed),
                        textAlign = TextAlign.Center,
                    )
                }

            is MetadataEditUiState.Loaded ->
                MetadataEditForm(
                    state = uiState,
                    onEvent = onEvent,
                    modifier = Modifier.padding(innerPadding),
                )
        }
    }
}

private data class FieldSpec(
    val field: MetadataField,
    val labelRes: Int,
    val singleLine: Boolean = true,
)

private val FIELDS =
    listOf(
        FieldSpec(MetadataField.Title, R.string.metadata_edit_field_title),
        FieldSpec(MetadataField.Series, R.string.metadata_edit_field_series),
        FieldSpec(MetadataField.IssueNumber, R.string.metadata_edit_field_issue_number),
        FieldSpec(MetadataField.Volume, R.string.metadata_edit_field_volume),
        FieldSpec(MetadataField.Summary, R.string.metadata_edit_field_summary, singleLine = false),
        FieldSpec(MetadataField.Writer, R.string.metadata_edit_field_writer),
        FieldSpec(MetadataField.Penciller, R.string.metadata_edit_field_penciller),
        FieldSpec(MetadataField.Genre, R.string.metadata_edit_field_genre),
        FieldSpec(MetadataField.Publisher, R.string.metadata_edit_field_publisher),
        FieldSpec(MetadataField.Year, R.string.metadata_edit_field_year),
    )

@Composable
private fun MetadataEditForm(
    state: MetadataEditUiState.Loaded,
    onEvent: (MetadataEditEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(FIELDS, key = { it.field }) { spec ->
                TextField(
                    value = state.form.valueFor(spec.field),
                    onValueChange = { onEvent(MetadataEditEvent.FieldChanged(spec.field, it)) },
                    label = { Text(stringResource(spec.labelRes)) },
                    singleLine = spec.singleLine,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                val labelRes =
                    when (state.form.readingDirection) {
                        null -> R.string.metadata_edit_direction_unset
                        ReadingDirection.Ltr -> R.string.metadata_edit_direction_ltr
                        ReadingDirection.Rtl -> R.string.metadata_edit_direction_rtl
                    }
                FilterChip(
                    selected = state.form.readingDirection != null,
                    onClick = { onEvent(MetadataEditEvent.ToggleReadingDirection) },
                    label = { Text(stringResource(labelRes)) },
                )
            }
            if (state.error != null) {
                item {
                    Text(state.error, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Button(
            onClick = { onEvent(MetadataEditEvent.Save) },
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
        ) {
            Text(stringResource(R.string.metadata_edit_save))
        }
    }
}

private fun MetadataEditForm.valueFor(field: MetadataField): String =
    when (field) {
        MetadataField.Title -> title
        MetadataField.Series -> series
        MetadataField.IssueNumber -> issueNumber
        MetadataField.Volume -> volume
        MetadataField.Summary -> summary
        MetadataField.Writer -> writer
        MetadataField.Penciller -> penciller
        MetadataField.Genre -> genre
        MetadataField.Publisher -> publisher
        MetadataField.Year -> year
    }
