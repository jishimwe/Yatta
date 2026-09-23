package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.MetadataField
import com.jpishimwe.yatta.model.ReadingDirection
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaSlidingPillToggle
import com.jpishimwe.yatta.ui.designsystem.clampSeedFill
import com.jpishimwe.yatta.ui.designsystem.onSeedColor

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

/**
 * [seedColor] is the same cover seed [ComicSheetHeader] and the view-mode primary button already
 * carry (#50) — run through [clampSeedFill]/[onSeedColor] here rather than passed pre-clamped, since
 * [ComicSheetEditBody]'s other sections have no fill of their own to share the computation with.
 */
@Composable
internal fun ComicSheetReadingSection(
    direction: ReadingDirection?,
    onDirectionSelected: (ReadingDirection?) -> Unit,
    seedColor: Color,
    modifier: Modifier = Modifier,
) {
    val fill = clampSeedFill(seedColor)
    Column(modifier) {
        ComicSheetSectionHeader(stringResource(R.string.metadata_edit_section_reading))
        YattaSlidingPillToggle(
            options = DIRECTION_OPTIONS,
            selectedOption = DIRECTION_OPTIONS.first { it.direction == direction },
            onOptionSelected = { onDirectionSelected(it.direction) },
            groupName = stringResource(R.string.metadata_edit_section_reading),
            labelProvider = { stringResource(it.labelRes) },
            indicatorColor = fill,
            onIndicatorColor = onSeedColor(fill),
        )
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
 * on the label row (D3), and — only when [ComicFieldActions.fetchedValues] has an entry that differs
 * from [value] — a "was: «fetched»" restore row under the field (D4).
 *
 * The lock glyph sits in [YattaField]'s `labelTrailing` slot rather than a trailing icon beside the
 * input: that slot is always present, so it can never be shifted sideways by the reset row's own
 * appearing/disappearing the way two icons sharing one trailing slot could (task 10, polish-18) —
 * the reset row lives on its own line below instead, where its appearance only grows the field
 * downward, never moves a control out from under a typing thumb.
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

    Column(modifier = modifier) {
        YattaField(
            value = value,
            onValueChange = { actions.onFieldChanged(field, it) },
            label = if (field in actions.changed) "$base ·" else base,
            singleLine = singleLine,
            labelTrailing = {
                val lockDescRes =
                    if (isLocked) {
                        R.string.comic_sheet_unlock_field
                    } else {
                        R.string.comic_sheet_lock_field
                    }
                Icon(
                    imageVector = if (isLocked) YattaIcons.Lock else YattaIcons.LockOpen,
                    contentDescription = stringResource(lockDescRes, base),
                    tint = if (isLocked) GlassContentColor else GlassMutedColor,
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(onClick = { actions.onToggleLock(field) })
                            .padding(5.dp),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (isOverridden && fetchedValue != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier =
                    Modifier
                        .padding(top = Spacing.xs, start = Spacing.sm)
                        .clickable(onClick = { actions.onReset(field) }),
            ) {
                Icon(
                    imageVector = YattaIcons.Refresh,
                    contentDescription = stringResource(R.string.comic_sheet_reset_field, base),
                    tint = GlassMutedColor,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = stringResource(R.string.comic_sheet_reset_field_inline, fetchedValue),
                    style = MaterialTheme.typography.labelSmall,
                    color = GlassMutedColor,
                )
            }
        }
    }
}
