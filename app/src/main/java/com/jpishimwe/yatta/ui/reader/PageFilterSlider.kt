package com.jpishimwe.yatta.ui.reader

// Split out of PageFilterSection.kt once it passed the 300-line cap — same precedent as
// SeriesDetailScreenContent's split. This file is the rail: one adjustment row and the
// hand-rolled slider under it.

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.jpishimwe.yatta.ui.designsystem.GlassContentColor
import com.jpishimwe.yatta.ui.designsystem.GlassMutedColor
import com.jpishimwe.yatta.ui.designsystem.Sizing
import com.jpishimwe.yatta.ui.theme.HankenGrotesk

private val LabelWidth = 76.dp
private val ValueWidth = 48.dp
private val TrackHeight = 4.dp
private val ThumbSize = 16.dp

/** The rail's own touch target — 44 dp, matching every other chrome control in the reader. The rail
 * itself is 4 dp; the rest is the grab area a finger actually needs. */
private val SliderHeight = Sizing.chrome

/**
 * One adjustment: name on the left, track in the middle, value on the right.
 *
 * [bipolar] ranges run −1..1 and **fill outward from the centre**, not from the left end. Material's
 * default track fills left-to-thumb, so a neutral brightness of 0 painted half the rail in the
 * accent colour and read as "50 % on" — the single most misleading thing in this panel. A centre
 * origin makes untouched look untouched, and makes the direction of an adjustment readable at a
 * glance rather than only from the number.
 */
@Composable
internal fun FilterSliderRow(
    label: String,
    value: Float,
    bipolar: Boolean,
    onValueChange: (Float) -> Unit,
    seedFill: Color,
    modifier: Modifier = Modifier,
) {
    val range = if (bipolar) -1f..1f else 0f..1f
    val origin = if (bipolar) 0.5f else 0f
    val fraction = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = GlassMutedColor,
            maxLines = 1,
            modifier = Modifier.width(LabelWidth),
        )
        FilterSlider(
            value = value,
            onValueChange = onValueChange,
            range = range,
            origin = origin,
            fraction = fraction,
            accessibleName = label,
            seedFill = seedFill,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = filterValueLabel(value, bipolar),
            style =
                MaterialTheme.typography.labelMedium.copy(
                    fontFamily = HankenGrotesk,
                    fontFeatureSettings = "tnum",
                ),
            // Neutral recedes: at rest the whole column should read as "untouched", not as data.
            color = if (value == 0f) GlassMutedColor else GlassContentColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(ValueWidth),
        )
    }
}

/**
 * A 20 % white rail with a seeded fill run from [origin] to the thumb, a hairline tick at the origin
 * so the neutral point stays findable once the fill covers ground, and a seeded thumb.
 *
 * Hand-rolled rather than a Material `Slider`. Two reasons, and the second is the real one:
 * supplying a custom `track`/`thumb` needs `@ExperimentalMaterial3Api`, which this codebase opts
 * into **nowhere**, and drawing the rail directly is what lets it follow §6's `CoverProgress`
 * recipe — a colored fill on a white-alpha track, which reads identically over any page, where a
 * Material track tinted from its own accent does not. `PageTracker`'s scrub rail is the precedent.
 *
 * The down event is consumed so a drag that starts on a rail scrubs it rather than dragging the
 * whole sheet toward dismissal.
 */
@Composable
private fun FilterSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    origin: Float,
    fraction: Float,
    accessibleName: String,
    seedFill: Color,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableFloatStateOf(0f) }
    val thumbRadiusPx = with(LocalDensity.current) { ThumbSize.toPx() / 2f }
    val updatedOnValueChange by rememberUpdatedState(onValueChange)

    fun valueAt(x: Float): Float {
        val usable = (widthPx - 2f * thumbRadiusPx).coerceAtLeast(1f)
        val f = ((x - thumbRadiusPx) / usable).coerceIn(0f, 1f)
        return range.start + f * (range.endInclusive - range.start)
    }

    Box(
        modifier =
            modifier
                .height(SliderHeight)
                .onSizeChanged { widthPx = it.width.toFloat() }
                .pointerInput(range, widthPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        updatedOnValueChange(valueAt(down.position.x))
                        drag(down.id) { change ->
                            change.consume()
                            updatedOnValueChange(valueAt(change.position.x))
                        }
                    }
                }.semantics {
                    contentDescription = accessibleName
                    progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                    setProgress { target ->
                        updatedOnValueChange(target.coerceIn(range.start, range.endInclusive))
                        true
                    }
                },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = TrackHeight.toPx()
            val centreY = size.height / 2f
            val usable = size.width - 2f * thumbRadiusPx
            val originX = thumbRadiusPx + origin * usable
            val valueX = thumbRadiusPx + fraction * usable

            drawLine(
                color = Color.White.copy(alpha = 0.20f),
                start = Offset(stroke / 2f, centreY),
                end = Offset(size.width - stroke / 2f, centreY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            // Under the fill: at rest the fill has zero length, so this tick is what marks neutral.
            if (origin > 0f) {
                drawLine(
                    color = Color.White.copy(alpha = 0.38f),
                    start = Offset(originX, centreY - 5.dp.toPx()),
                    end = Offset(originX, centreY + 5.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
            drawLine(
                color = seedFill,
                start = Offset(minOf(originX, valueX), centreY),
                end = Offset(maxOf(originX, valueX), centreY),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawCircle(color = seedFill, radius = thumbRadiusPx, center = Offset(valueX, centreY))
        }
    }
}
