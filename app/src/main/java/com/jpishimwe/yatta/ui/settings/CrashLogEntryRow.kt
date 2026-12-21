package com.jpishimwe.yatta.ui.settings

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.CrashLogEntry
import com.jpishimwe.yatta.model.CrashLogKind
import com.jpishimwe.yatta.ui.designsystem.GlassChip
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.bidiIsolate

@Composable
internal fun CrashLogEntryRow(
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
internal fun kindLabel(kind: CrashLogKind): String =
    when (kind) {
        CrashLogKind.UncaughtException -> stringResource(R.string.crash_log_kind_uncaught)
        CrashLogKind.Anr -> stringResource(R.string.crash_log_kind_anr)
        CrashLogKind.NativeCrash -> stringResource(R.string.crash_log_kind_native_crash)
        CrashLogKind.LowMemory -> stringResource(R.string.crash_log_kind_low_memory)
        CrashLogKind.ExcessiveResource -> stringResource(R.string.crash_log_kind_excessive_resource)
        CrashLogKind.UserReport -> stringResource(R.string.crash_log_kind_user_report)
    }

internal fun relativeTime(timestampMillis: Long): String =
    DateUtils
        .getRelativeTimeSpanString(
            timestampMillis,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
        ).toString()
