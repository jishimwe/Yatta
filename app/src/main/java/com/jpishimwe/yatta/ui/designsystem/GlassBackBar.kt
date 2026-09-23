package com.jpishimwe.yatta.ui.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.theme.BricolageGrotesque
import com.jpishimwe.yatta.ui.theme.YattaTheme
import dev.chrisbanes.haze.HazeState

/**
 * The screen-title chrome cluster — a back circle plus a labelled pill — that
 * `RecentlyAddedScreenContent`, `SeriesPageGridScreenContent`, `AboutLicensesScreenContent` and
 * `CrashLogScreenContent` each hand-rolled identically (design-system audit F7, #104). `ReaderTopBar`
 * is deliberately **not** routed through this: its back+identity cluster sits in a `SpaceBetween` row
 * alongside a direction toggle and an overflow button, its title uses plain `labelLarge` (no
 * [BricolageGrotesque] override) and carries its own conditional semantics — a materially different
 * shape, not a copy of this one.
 *
 * [actions] appends further [FloatingGlassCircle]/[FloatingGlassPill] siblings after the title pill,
 * in the same row — for a screen whose back bar needs more than back+title, without forcing a second
 * positioned [Row] the way `CrashLogScreenContent`'s trailing cluster still does.
 *
 * Callers position this themselves (`Modifier.align(Alignment.TopStart).statusBarsPadding().padding(…)`
 * inside their own [Box]) — this composable only owns the row's own content, not its placement.
 */
@Composable
fun GlassBackBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    hazeState: HazeState? = LocalHazeState.current,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier,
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
                text = title,
                style =
                    MaterialTheme.typography.labelLarge.copy(
                        fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.SemiBold,
                    ),
            )
        }
        actions()
    }
}

@Preview
@Composable
private fun GlassBackBarPreview() {
    YattaTheme {
        Box(modifier = Modifier.background(Color.Black).padding(24.dp)) {
            GlassBackBar(title = "Recently Added", onBack = {})
        }
    }
}
