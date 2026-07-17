package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaIcons

/**
 * The per-field decorations every [YattaField] in edit mode carries, bundled so section composables
 * don't thread six positional params through every call site: [changed] marks the "edited" dot (D7),
 * [locked] seeds the lock toggle (D3), [fetchedValues] drives the reset-to-fetched button (D4).
 */
internal class ComicFieldActions(
    val changed: Set<MetadataField>,
    val locked: Set<MetadataField>,
    val fetchedValues: Map<MetadataField, String>,
    val onFieldChanged: (MetadataField, String) -> Unit,
    val onToggleLock: (MetadataField) -> Unit,
    val onReset: (MetadataField) -> Unit,
)

/**
 * Edit-mode field groups for the combined comic sheet — ported from the retired
 * `ui.metadata.MetadataFieldSections` onto [ComicMetadataForm]/[MetadataField] so this sheet has no
 * dependency on the files stage 6 deletes.
 *
 * Title isn't a row here (stage 5, D6): it moved to the header's own FLIP between the display
 * headline and an inline input — "the one element that shares identity across modes". Losing its
 * lock toggle in that move is a wash, not a regression: `MetadataApplier` never overlays Title from
 * a fetch (`title = existing?.title`, unconditionally), so a Title lock was already a no-op.
 */
@Composable
internal fun ComicSheetIdentitySection(
    form: ComicMetadataForm,
    actions: ComicFieldActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        ComicSheetSectionHeader(stringResource(R.string.metadata_edit_section_identity))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            ComicMetadataTextField(
                MetadataField.Series,
                form.series,
                R.string.metadata_edit_field_series,
                actions,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                ComicMetadataTextField(
                    MetadataField.IssueNumber,
                    form.issueNumber,
                    R.string.metadata_edit_field_issue_number,
                    actions,
                    modifier = Modifier.weight(1f),
                )
                ComicMetadataTextField(
                    MetadataField.Volume,
                    form.volume,
                    R.string.metadata_edit_field_volume,
                    actions,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
internal fun ComicSheetCreditsSection(
    form: ComicMetadataForm,
    actions: ComicFieldActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        ComicSheetSectionHeader(stringResource(R.string.metadata_edit_section_credits))
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            ComicMetadataTextField(
                MetadataField.Writer,
                form.writer,
                R.string.metadata_edit_field_writer,
                actions,
            )
            ComicMetadataTextField(
                MetadataField.Penciller,
                form.penciller,
                R.string.metadata_edit_field_penciller,
                actions,
            )
            ComicMetadataTextField(
                MetadataField.Genre,
                form.genre,
                R.string.metadata_edit_field_genre,
                actions,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                ComicMetadataTextField(
                    MetadataField.Publisher,
                    form.publisher,
                    R.string.metadata_edit_field_publisher,
                    actions,
                    modifier = Modifier.weight(1f),
                )
                ComicMetadataTextField(
                    MetadataField.Year,
                    form.year,
                    R.string.metadata_edit_field_year,
                    actions,
                    modifier = Modifier.weight(1f),
                )
            }
            ComicMetadataTextField(
                MetadataField.Summary,
                form.summary,
                R.string.metadata_edit_field_summary,
                actions,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ComicSheetReadingSection(
    direction: ReadingDirection?,
    onDirectionSelected: (ReadingDirection?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        ComicSheetSectionHeader(stringResource(R.string.metadata_edit_section_reading))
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

@Composable
private fun ComicSheetSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = GlassContentColor,
        modifier = Modifier.padding(bottom = Spacing.sm),
    )
}

/**
 * Binds one [MetadataField] to a [YattaField]: a "·" on the label when changed (D7), a lock toggle
 * (D3), and — only when [ComicFieldActions.fetchedValues] has an entry that differs from [value] — a
 * reset-to-fetched button (D4).
 */
@Composable
private fun ComicMetadataTextField(
    field: MetadataField,
    value: String,
    labelRes: Int,
    actions: ComicFieldActions,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
) {
    val base = stringResource(labelRes)
    val isLocked = field in actions.locked
    val fetchedValue = actions.fetchedValues[field]
    val isOverridden = fetchedValue != null && fetchedValue != value

    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        YattaField(
            value = value,
            onValueChange = { actions.onFieldChanged(field, it) },
            label = if (field in actions.changed) "$base ·" else base,
            singleLine = singleLine,
            modifier = Modifier.weight(1f),
        )
        if (isOverridden) {
            IconButton(onClick = { actions.onReset(field) }) {
                Icon(
                    imageVector = YattaIcons.Refresh,
                    contentDescription = stringResource(R.string.comic_sheet_reset_field, base),
                    tint = GlassMutedColor,
                )
            }
        }
        val lockDescRes =
            if (isLocked) R.string.comic_sheet_unlock_field else R.string.comic_sheet_lock_field
        IconButton(onClick = { actions.onToggleLock(field) }) {
            Icon(
                imageVector = if (isLocked) YattaIcons.Lock else YattaIcons.LockOpen,
                contentDescription = stringResource(lockDescRes, base),
                tint = if (isLocked) GlassContentColor else GlassMutedColor,
            )
        }
    }
}
