package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.jpishimwe.yatta.ui.theme.YattaTheme

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    topPadding: Dp = Spacing.xl,
) {
    Row(
        // Horizontal insets come from the parent (grid/page margin); only own the vertical rhythm.
        modifier =
            modifier
                .fillMaxWidth()
                .padding(
                    top = topPadding,
                    bottom = Spacing.sm,
                ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Preview
@Composable
private fun SectionHeaderPreview() {
    YattaTheme {
        SectionHeader(title = "Continue Reading", actionLabel = "See all", onAction = {})
    }
}
