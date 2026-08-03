package com.jpishimwe.yatta.ui.comic

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.ui.designsystem.GlassBorderColor
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.SheetIconButton
import com.jpishimwe.yatta.ui.designsystem.Spacing
import com.jpishimwe.yatta.ui.designsystem.YattaIcons
import com.jpishimwe.yatta.ui.designsystem.YattaShapes
import com.jpishimwe.yatta.ui.designsystem.YattaTonalButton

/**
 * Deliberately content-sized, not [fillMaxHeight] — the sheet is measured while this is on screen,
 * and a skeleton that fills the height cap makes the panel open at nearly full height and then
 * visibly collapse onto the real (usually much shorter) body a moment later. Sized to approximate
 * the loaded header plus a few lines of summary instead, so the arrival of real content is a small
 * settle rather than a lurch.
 */
@Composable
internal fun ComicSheetSkeleton(onDismiss: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier =
                    Modifier
                        .width(72.dp)
                        .aspectRatio(2f / 3f)
                        .clip(YattaShapes.cover)
                        .background(GlassBorderColor),
            )
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }
        Column(
            modifier =
                Modifier.fillMaxWidth().padding(
                    horizontal = Spacing.lg,
                    vertical = Spacing.lg,
                ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            repeat(3) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(GlassBorderColor),
                )
            }
        }
    }
}

/**
 * [onRetry] re-runs the load (task 8). There is no filename to show alongside it: this state fires
 * when the comic's own Room row is gone (the underlying [com.jpishimwe.yatta.model.Comic] this
 * sheet would need to name itself is exactly what's missing), so the message names the situation
 * instead of the file.
 */
@Composable
internal fun ComicSheetErrorBody(
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    // Content-sized for the same reason as ComicSheetSkeleton — a short message should not open a
    // full-height panel.
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalArrangement = Arrangement.End,
        ) {
            SheetIconButton(
                icon = YattaIcons.Close,
                contentDescription = stringResource(R.string.metadata_edit_close_desc),
                onClick = onDismiss,
            )
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = stringResource(R.string.comic_sheet_load_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = GlassContentColor,
                textAlign = TextAlign.Center,
            )
            YattaTonalButton(
                text = stringResource(R.string.reader_retry),
                onClick = onRetry,
                modifier = Modifier.padding(top = Spacing.lg),
            )
        }
    }
}
