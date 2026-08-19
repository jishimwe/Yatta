package com.jpishimwe.yatta.ui.settings

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CrashLogEntry
import com.jpishimwe.yatta.model.CrashLogKind
import com.jpishimwe.yatta.ui.designsystem.EmptyState
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassCircle
import com.jpishimwe.yatta.ui.designsystem.FloatingGlassPill
import com.jpishimwe.yatta.ui.designsystem.GlassChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.bidiIsolate
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

@Composable
fun CrashLogScreenContent(
    uiState: CrashLogUiState,
    onEvent: (CrashLogEvent) -> Unit,
    onBack: () -> Unit,
    onReportProblem: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hazeState = rememberHazeState()
    var expandedIds by remember { mutableStateOf(setOf<String>()) }

    Box(modifier = modifier.fillMaxSize()) {
        when (uiState) {
            CrashLogUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            CrashLogUiState.Empty -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = YattaIcons.Info,
                        title = stringResource(R.string.crash_log_empty_title),
                        subtitle = stringResource(R.string.crash_log_empty_subtitle),
                    )
                }
            }

            is CrashLogUiState.Loaded -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().hazeSource(state = hazeState),
                    contentPadding =
                        PaddingValues(
                            start = Spacing.lg,
                            end = Spacing.lg,
                            top =
                                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                                    44.dp + Spacing.lg * 2,
                            bottom =
                                WindowInsets.navigationBars
                                    .asPaddingValues()
                                    .calculateBottomPadding() + Spacing.xxl,
                        ),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    items(uiState.entries, key = { it.id }) { entry ->
                        CrashLogEntryRow(
                            entry = entry,
                            expanded = entry.id in expandedIds,
                            onToggleExpand = {
                                val wasExpanded = entry.id in expandedIds
                                expandedIds =
                                    if (wasExpanded) {
                                        expandedIds - entry.id
                                    } else {
                                        expandedIds +
                                            entry.id
                                    }
                                if (!wasExpanded && entry.fullText == null) {
                                    onEvent(CrashLogEvent.Expand(entry.id))
                                }
                            },
                            onShare =
                                if (entry.filePath != null) {
                                    { onEvent(CrashLogEvent.Share(entry.id)) }
                                } else {
                                    null
                                },
                            onDelete =
                                if (entry.filePath != null) {
                                    { onEvent(CrashLogEvent.Delete(entry.id)) }
                                } else {
                                    null
                                },
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FloatingGlassCircle(onClick = onBack, hazeState = hazeState) {
                Icon(
                    imageVector = YattaIcons.ArrowBack,
                    contentDescription = stringResource(R.string.reader_back),
                )
            }
            FloatingGlassPill(hazeState = hazeState) {
                Text(
                    text = stringResource(R.string.crash_log_title),
                    style =
                        MaterialTheme.typography.labelLarge.copy(
                            fontFamily = BricolageGrotesque,
                            fontWeight = FontWeight.SemiBold,
                        ),
                )
            }
        }

        Row(
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(Spacing.lg),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Report a problem (crash-visibility-plan Layer 7, #41) — reachable with no comic open
            // and regardless of whether the list has any entries, unlike Clear-all below.
            FloatingGlassCircle(onClick = onReportProblem, hazeState = hazeState) {
                Icon(
                    imageVector = YattaIcons.Info,
                    contentDescription = stringResource(R.string.crash_log_report_problem_desc),
                )
            }
            if (uiState is CrashLogUiState.Loaded && uiState.entries.isNotEmpty()) {
                FloatingGlassCircle(
                    onClick = { onEvent(CrashLogEvent.ClearAll) },
                    hazeState = hazeState,
                ) {
                    Icon(
                        imageVector = YattaIcons.Delete,
                        contentDescription = stringResource(R.string.crash_log_clear_all_desc),
                    )
                }
            }
        }
    }
}

@Composable
private fun CrashLogEntryRow(
    entry: CrashLogEntry,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onShare: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(
                    onClick = onToggleExpand,
                ).padding(vertical = Spacing.sm),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = GlassContentColor,
                )
                Text(
                    text = "${bidiIsolate(
                        relativeTime(entry.timestampMillis),
                    )} · ${entry.subtitle}",
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMutedColor,
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                )
            }
            GlassChip(label = kindLabel(entry.kind))
            if (onShare != null) {
                IconButton(onClick = onShare) {
                    Icon(
                        imageVector = YattaIcons.Share,
                        contentDescription = stringResource(R.string.crash_log_share_desc),
                        tint = GlassContentColor,
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = YattaIcons.Delete,
                        contentDescription = stringResource(R.string.crash_log_delete_desc),
                        tint = GlassContentColor,
                    )
                }
            }
        }
        if (expanded) {
            Text(
                text = entry.fullText ?: stringResource(R.string.crash_log_loading_trace),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = GlassContentColor,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = Spacing.sm),
            )
        }
    }
}

@Composable
private fun kindLabel(kind: CrashLogKind): String =
    when (kind) {
        CrashLogKind.UncaughtException -> stringResource(R.string.crash_log_kind_uncaught)
        CrashLogKind.Anr -> stringResource(R.string.crash_log_kind_anr)
        CrashLogKind.NativeCrash -> stringResource(R.string.crash_log_kind_native_crash)
        CrashLogKind.LowMemory -> stringResource(R.string.crash_log_kind_low_memory)
        CrashLogKind.ExcessiveResource -> stringResource(R.string.crash_log_kind_excessive_resource)
        CrashLogKind.UserReport -> stringResource(R.string.crash_log_kind_user_report)
    }

private fun relativeTime(timestampMillis: Long): String =
    DateUtils
        .getRelativeTimeSpanString(
            timestampMillis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()

@Preview
@Composable
@Suppress("SdCardPath")
private fun CrashLogScreenContentLoadedPreview() {
    // Fixture timestamps are an offset from render-time `now`, not a fixed literal epoch — a
    // literal would make the rendered relative-time string ("2 hours ago") drift with calendar
    // time and churn the auto-generated Roborazzi golden on every future re-record. An offset
    // computed at render time reads the same way on every render, in CI or locally.
    val now = System.currentTimeMillis()
    YattaTheme {
        CrashLogScreenContent(
            uiState =
                CrashLogUiState.Loaded(
                    entries =
                        listOf(
                            CrashLogEntry(
                                id = "crash-1.txt",
                                timestampMillis = now - 2 * DateUtils.HOUR_IN_MILLIS,
                                kind = CrashLogKind.UncaughtException,
                                title = "NullPointerException",
                                subtitle = "Attempt to invoke virtual method on a null object",
                                filePath = "/data/user/0/crash-logs/crash-1.txt",
                                fullText = null,
                            ),
                            CrashLogEntry(
                                id = "exit-1234-5678",
                                timestampMillis = now - DateUtils.DAY_IN_MILLIS,
                                kind = CrashLogKind.Anr,
                                title = "ANR",
                                subtitle = "Input dispatching timed out",
                                filePath = null,
                                fullText = "\"main\" prio=5 tid=1 Blocked\n  at com.jpishimwe...",
                            ),
                        ),
                ),
            onEvent = {},
            onBack = {},
            onReportProblem = {},
        )
    }
}

@Preview
@Composable
private fun CrashLogScreenContentEmptyPreview() {
    YattaTheme {
        CrashLogScreenContent(
            uiState = CrashLogUiState.Empty,
            onEvent = {},
            onBack = {},
            onReportProblem = {},
        )
    }
}
