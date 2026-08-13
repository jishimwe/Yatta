package com.jpishimwe.yatta.ui.comic

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassErrorColor
import com.jpishimwe.yatta.ui.designsystem.LocalReducedMotion
import com.jpishimwe.yatta.ui.designsystem.Motion
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaPrimaryButton
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton
import kotlinx.coroutines.delay

private const val SECTION_COUNT = 3
private const val SECTION_STAGGER_MS = 40L

/**
 * [ComicSheetMode.Edit]'s body — the field form (identity/credits/reading, ported from the retired
 * `MetadataEditSheetContent`) plus a Cancel/Save row. Save stays disabled while ![isDirty] (D7):
 * every write-back rewrites the archive and triggers a rescan, so a no-op tap must not fire one.
 *
 * The three sections reveal one after another (D6 "returns field-by-field, staggered") rather than
 * ten individual fields — section granularity reads as the same "assembling" motion without the
 * bookkeeping of ten separately-timed reveals. Collapses to all-at-once under [LocalReducedMotion].
 */
@Composable
internal fun ComicSheetEditBody(
    state: ComicSheetUiState.Loaded,
    seedColor: Color,
    onEvent: (ComicSheetEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reducedMotion = LocalReducedMotion.current
    var revealedSections by remember { mutableIntStateOf(if (reducedMotion) SECTION_COUNT else 0) }
    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            for (step in 1..SECTION_COUNT) {
                delay(SECTION_STAGGER_MS)
                revealedSections = step
            }
        }
    }

    val actions =
        ComicFieldActions(
            changed = changedFields(state.form, state.formSnapshot),
            locked = state.lockedFields,
            fetchedValues = state.fetchedValues,
            onFieldChanged = {
                field,
                value,
                ->
                onEvent(ComicSheetEvent.FieldChanged(field, value))
            },
            onToggleLock = { onEvent(ComicSheetEvent.ToggleFieldLock(it)) },
            onReset = { onEvent(ComicSheetEvent.ResetFieldToFetched(it)) },
        )

    Column(modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg),
        ) {
            StaggeredSection(visible = revealedSections >= 1) {
                ComicSheetIdentitySection(
                    form = state.form,
                    actions = actions,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
            }
            StaggeredSection(visible = revealedSections >= 2) {
                ComicSheetCreditsSection(
                    form = state.form,
                    actions = actions,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
            }
            StaggeredSection(visible = revealedSections >= 3) {
                ComicSheetReadingSection(
                    direction = state.form.readingDirection,
                    onDirectionSelected = { onEvent(ComicSheetEvent.ReadingDirectionSelected(it)) },
                    seedColor = seedColor,
                    modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.lg),
                )
            }
        }

        state.error?.let { error ->
            Text(
                text = error,
                color = GlassErrorColor,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
        }

        Row(
            modifier =
                Modifier.fillMaxWidth().padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.md,
                ),
            horizontalArrangement = Arrangement.End,
        ) {
            YattaTextButton(
                text = stringResource(R.string.metadata_edit_cancel),
                onClick = { onEvent(ComicSheetEvent.CancelEdit) },
                enabled = !state.isSaving,
                contentColor = GlassContentColor,
            )
            Row(modifier = Modifier.padding(start = Spacing.sm)) {
                YattaPrimaryButton(
                    text = stringResource(R.string.metadata_edit_save),
                    onClick = { onEvent(ComicSheetEvent.Save) },
                    enabled = !state.isSaving && state.isDirty,
                )
            }
        }
    }
}

@Composable
private fun StaggeredSection(
    visible: Boolean,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(Motion.effects) + slideInVertically(Motion.spatialIntOffset) { it / 6 },
    ) {
        content()
    }
}
