package com.jpishimwe.yatta.ui.metadata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.SectionHeader
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaField

/** Title, Series, and Issue/Volume — the fields that identify *which* comic this is. */
@Composable
internal fun IdentitySection(
    form: MetadataEditForm,
    onFieldChanged: (MetadataField, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        SectionHeader(title = stringResource(R.string.metadata_edit_section_identity))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MetadataTextField(
                MetadataField.Title,
                form.title,
                R.string.metadata_edit_field_title,
                onFieldChanged,
            )
            MetadataTextField(
                MetadataField.Series,
                form.series,
                R.string.metadata_edit_field_series,
                onFieldChanged,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                MetadataTextField(
                    MetadataField.IssueNumber,
                    form.issueNumber,
                    R.string.metadata_edit_field_issue_number,
                    onFieldChanged,
                    modifier = Modifier.weight(1f),
                )
                MetadataTextField(
                    MetadataField.Volume,
                    form.volume,
                    R.string.metadata_edit_field_volume,
                    onFieldChanged,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Writer, Penciller, Genre, Publisher/Year, and Summary — everything else the writer schema supports. */
@Composable
internal fun CreditsSection(
    form: MetadataEditForm,
    onFieldChanged: (MetadataField, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        SectionHeader(title = stringResource(R.string.metadata_edit_section_credits))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            MetadataTextField(
                MetadataField.Writer,
                form.writer,
                R.string.metadata_edit_field_writer,
                onFieldChanged,
            )
            MetadataTextField(
                MetadataField.Penciller,
                form.penciller,
                R.string.metadata_edit_field_penciller,
                onFieldChanged,
            )
            MetadataTextField(
                MetadataField.Genre,
                form.genre,
                R.string.metadata_edit_field_genre,
                onFieldChanged,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                MetadataTextField(
                    MetadataField.Publisher,
                    form.publisher,
                    R.string.metadata_edit_field_publisher,
                    onFieldChanged,
                    modifier = Modifier.weight(1f),
                )
                MetadataTextField(
                    MetadataField.Year,
                    form.year,
                    R.string.metadata_edit_field_year,
                    onFieldChanged,
                    modifier = Modifier.weight(1f),
                )
            }
            MetadataTextField(
                MetadataField.Summary,
                form.summary,
                R.string.metadata_edit_field_summary,
                onFieldChanged,
                singleLine = false,
            )
        }
    }
}

private data class DirectionOption(
    val direction: ReadingDirection?,
    val labelRes: Int,
)

private val DIRECTION_OPTIONS =
    listOf(
        DirectionOption(null, R.string.metadata_edit_direction_unset),
        DirectionOption(ReadingDirection.Ltr, R.string.metadata_edit_direction_ltr),
        DirectionOption(ReadingDirection.Rtl, R.string.metadata_edit_direction_rtl),
    )

/** A 3-way segmented Unset/LTR/RTL control for [com.jpishimwe.yatta.model.ComicMetadata.readingDirection]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReadingSection(
    direction: ReadingDirection?,
    onDirectionSelected: (ReadingDirection?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        SectionHeader(title = stringResource(R.string.metadata_edit_section_reading))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DIRECTION_OPTIONS.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = direction == option.direction,
                    onClick = { onDirectionSelected(option.direction) },
                    shape =
                        SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = DIRECTION_OPTIONS.size,
                        ),
                    label = { Text(stringResource(option.labelRes)) },
                )
            }
        }
    }
}

/**
 * Binds one [MetadataField] to a [YattaField]. Every field on this sheet routes through here, so the
 * form's material is decided in exactly one place.
 */
@Composable
private fun MetadataTextField(
    field: MetadataField,
    value: String,
    labelRes: Int,
    onFieldChanged: (MetadataField, String) -> Unit,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    YattaField(
        value = value,
        onValueChange = { onFieldChanged(field, it) },
        label = stringResource(labelRes),
        singleLine = singleLine,
        modifier = modifier.fillMaxWidth(),
    )
}
