package com.jpishimwe.yatta.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.ModalAnchor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaActionSheet
import com.jpishimwe.yatta.ui.designsystem.YattaField
import com.jpishimwe.yatta.ui.designsystem.YattaTextButton
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton

/**
 * The report sheet's content (crash-visibility-plan Layer 7, #41) — a task-panel-family sheet
 * (Modal Grammar): two [YattaField]s over a read-only rendering of the captured [ReportContext]
 * when non-null, plus the two exits. Neither exit dismisses the sheet (task 18/23): Share hands
 * off to the OS chooser while this sheet stays open behind it, and a user may reasonably Share,
 * notice a typo, fix it, then also Open on GitHub — both writes land on the same on-disk report
 * (`ReportProblemViewModel`'s memoize-by-path note).
 *
 * Deliberately has no `@Preview`: it calls [YattaActionSheet] directly, which needs a real
 * `GlassModalController`/host and throws in a bare preview — the same reason `SettingsSheet` (whose
 * Library group folded in the once-separate `ManageLibrariesSheet`, Pass 3/#34) has none either
 * (see `YattaActionSheetPreview`'s KDoc in `YattaBottomSheet.kt`).
 */
@Composable
fun ReportProblemSheetContent(
    uiState: ReportProblemUiState,
    onEvent: (ReportProblemEvent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: ModalAnchor? = null,
) {
    YattaActionSheet(
        title = stringResource(R.string.report_problem_title),
        onDismiss = onDismiss,
        modifier = modifier,
        anchor = anchor,
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            YattaField(
                value = uiState.title,
                onValueChange = { onEvent(ReportProblemEvent.TitleChanged(it)) },
                label = stringResource(R.string.report_problem_title_label),
            )
            YattaField(
                value = uiState.description,
                onValueChange = { onEvent(ReportProblemEvent.DescriptionChanged(it)) },
                label = stringResource(R.string.report_problem_description_label),
                singleLine = false,
            )
            val context = uiState.context
            if (context != null) {
                ReportContextSection(context)
            }
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            horizontalArrangement = Arrangement.End,
        ) {
            YattaTextButton(
                text = stringResource(R.string.report_problem_share),
                onClick = { onEvent(ReportProblemEvent.Share) },
                contentColor = GlassContentColor,
            )
            YattaTonalButton(
                text = stringResource(R.string.report_problem_open_github),
                onClick = { onEvent(ReportProblemEvent.OpenGithub) },
            )
        }
    }
}

/** Read-only rendering of the same fields `ReportContext.toReportSection` persists — a labelled
 * row list reads better here than the monospace text block the persisted report body uses, so this
 * doesn't reuse that formatter verbatim. */
@Composable
private fun ReportContextSection(context: ReportContext) {
    Column {
        Text(
            text = stringResource(R.string.report_problem_context_title),
            style = MaterialTheme.typography.labelSmall,
            color = GlassMutedColor,
        )
        ContextRow(
            stringResource(R.string.report_problem_context_comic),
            context.comicLabel ?: stringResource(R.string.report_problem_context_comic_none),
        )
        ContextRow(
            stringResource(R.string.report_problem_context_reading_mode),
            context.readingMode,
        )
        ContextRow(
            stringResource(R.string.report_problem_context_page),
            stringResource(
                R.string.reader_page_actions_info_detail,
                context.pageIndex + 1,
                context.pageCount,
            ),
        )
        ContextRow(stringResource(R.string.report_problem_context_direction), context.direction)
        ContextRow(
            stringResource(R.string.report_problem_context_window_width),
            context.windowWidthSizeClass,
        )
        ContextRow(stringResource(R.string.report_problem_context_filters), context.filterSpec)
    }
}

@Composable
private fun ContextRow(
    label: String,
    value: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = GlassMutedColor)
        Text(text = value, style = MaterialTheme.typography.bodySmall, color = GlassContentColor)
    }
}
