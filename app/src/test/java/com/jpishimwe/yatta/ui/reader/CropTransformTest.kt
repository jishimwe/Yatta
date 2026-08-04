package com.jpishimwe.yatta.ui.reader

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.jpishimwe.yatta.model.CropBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DELTA = 1e-3f

/** A page and a viewport with deliberately different aspect ratios, so letterboxing is exercised. */
private val PAGE = Size(1000f, 1500f)
private val VIEWPORT = Size(800f, 1200f)

/**
 * Replicates the clamp telephoto applies in `Rect.calculateTopLeftToOverlapWith`: when the content
 * is wider/taller than the viewport it coerces the content's top-left into
 * `[viewportEdge - contentSize, 0]`, so the content always covers the viewport. Duplicated here on
 * purpose — the whole viability of expressing a crop as (ContentScale, Alignment) rests on the
 * crop's offset already satisfying this, so the test asserts against telephoto's real formula
 * rather than a paraphrase of it.
 */
private fun clampRange(
    contentSize: Int,
    viewportSize: Int,
): ClosedFloatingPointRange<Float> = (viewportSize - contentSize).toFloat()..0f

class CropTransformTest {
    private fun scaledPage(
        bounds: CropBounds,
        base: ContentScale = ContentScale.Fit,
    ): IntSize {
        val factor = CroppedContentScale(bounds, base).computeScaleFactor(PAGE, VIEWPORT)
        return IntSize(
            (PAGE.width * factor.scaleX).roundToInt(),
            (PAGE.height * factor.scaleY).roundToInt(),
        )
    }

    @Test
    fun `a full crop scales exactly like the wrapped ContentScale`() {
        val cropped =
            CroppedContentScale(CropBounds.Full, ContentScale.Fit)
                .computeScaleFactor(PAGE, VIEWPORT)
        val plain = ContentScale.Fit.computeScaleFactor(PAGE, VIEWPORT)

        assertEquals(plain.scaleX, cropped.scaleX, DELTA)
        assertEquals(plain.scaleY, cropped.scaleY, DELTA)
    }

    @Test
    fun `a full crop alignment matches the wrapped Alignment`() {
        val size = IntSize(900, 1400)
        val space = IntSize(800, 1200)

        assertEquals(
            Alignment.Center.align(size, space, LayoutDirection.Ltr),
            CropAlignment(
                CropBounds.Full,
                Alignment.Center,
            ).align(size, space, LayoutDirection.Ltr),
        )
    }

    @Test
    fun `cropping scales the page up, which is what drives finer tile decode`() {
        // The fidelity assertion. SubSamplingImageState derives its tile sample size from
        // contentTransformation.scale (= baseZoom x userZoom), so a larger baseZoomFactor means
        // tiles are decoded at the cropped resolution rather than magnified after the fact.
        val bounds = CropBounds(left = 0.1f, top = 0.05f, right = 0.9f, bottom = 0.95f)
        val cropped =
            CroppedContentScale(bounds, ContentScale.Fit).computeScaleFactor(PAGE, VIEWPORT)
        val plain = ContentScale.Fit.computeScaleFactor(PAGE, VIEWPORT)

        assertTrue(
            cropped.scaleX > plain.scaleX,
            "cropped scale ${cropped.scaleX} must exceed un-cropped ${plain.scaleX}",
        )
    }

    @Test
    fun `the crop box exactly fills the constraining viewport axis`() {
        val bounds = CropBounds(left = 0.1f, top = 0.05f, right = 0.9f, bottom = 0.95f)
        val factor =
            CroppedContentScale(
                bounds,
                ContentScale.Fit,
            ).computeScaleFactor(PAGE, VIEWPORT)

        // 0.9 of a 1500px page is 1350px; fitting that into 1200px is the binding constraint.
        val cropHeightOnScreen = PAGE.height * bounds.height * factor.scaleY
        assertEquals(VIEWPORT.height, cropHeightOnScreen, DELTA)
    }

    @Test
    fun `the crop box lands centred in the viewport`() {
        val bounds = CropBounds(left = 0.1f, top = 0.05f, right = 0.9f, bottom = 0.95f)
        val page = scaledPage(bounds)
        val offset = CropAlignment(bounds).align(page, VIEWPORT.toIntSize(), LayoutDirection.Ltr)

        // Where the crop box's top-left ends up in viewport coordinates.
        val cropTopLeft =
            IntOffset(
                offset.x + (page.width * bounds.left).roundToInt(),
                offset.y + (page.height * bounds.top).roundToInt(),
            )
        val cropOnScreen =
            IntSize(
                (page.width * bounds.width).roundToInt(),
                (page.height * bounds.height).roundToInt(),
            )

        // Asserted to within a pixel, not exactly: every step here lands on an integer
        // (Alignment.align returns an IntOffset, and Compose's BiasAlignment rounds
        // `(space - size) / 2f` rather than dividing integers), so a half-pixel centre legitimately
        // rounds either way. The first draft of this test asserted `(space - size) / 2` with
        // *integer* division and failed by exactly 1px — the expectation was wrong, not the crop.
        val expectedX = (VIEWPORT.width.toInt() - cropOnScreen.width) / 2f
        val expectedY = (VIEWPORT.height.toInt() - cropOnScreen.height) / 2f
        assertTrue(
            abs(cropTopLeft.x - expectedX) <= 1f,
            "crop x=${cropTopLeft.x} not centred (expected ~$expectedX)",
        )
        assertTrue(
            abs(cropTopLeft.y - expectedY) <= 1f,
            "crop y=${cropTopLeft.y} not centred (expected ~$expectedY)",
        )
    }

    @Test
    fun `an off-centre crop's offset already satisfies telephoto's pan clamp`() {
        // The load-bearing invariant. If the offset fell outside this range, telephoto's
        // coerceWithinContentBounds would drag the page back until it covered the viewport,
        // silently undoing the crop on every gesture.
        val bounds = CropBounds(left = 0.2f, top = 0.3f, right = 0.7f, bottom = 0.8f)
        val page = scaledPage(bounds)
        val offset = CropAlignment(bounds).align(page, VIEWPORT.toIntSize(), LayoutDirection.Ltr)

        assertTrue(
            offset.x.toFloat() in clampRange(page.width, VIEWPORT.width.toInt()),
            "x=${offset.x} outside clamp ${clampRange(page.width, VIEWPORT.width.toInt())}",
        )
        assertTrue(
            offset.y.toFloat() in clampRange(page.height, VIEWPORT.height.toInt()),
            "y=${offset.y} outside clamp ${clampRange(page.height, VIEWPORT.height.toInt())}",
        )
    }

    @Test
    fun `corner crops sit exactly on the clamp boundary and are still admissible`() {
        // The tightest possible case: a crop flush against the page's edges has no slack at all on
        // one side, so if the invariant were going to break anywhere it would break here.
        listOf(
            CropBounds(0f, 0f, 0.5f, 0.5f),
            CropBounds(0.5f, 0.5f, 1f, 1f),
        ).forEach { bounds ->
            val page = scaledPage(bounds)
            val offset =
                CropAlignment(
                    bounds,
                ).align(page, VIEWPORT.toIntSize(), LayoutDirection.Ltr)

            assertTrue(
                offset.x.toFloat() in clampRange(page.width, VIEWPORT.width.toInt()),
                "$bounds: x=${offset.x} outside ${clampRange(page.width, VIEWPORT.width.toInt())}",
            )
            assertTrue(
                offset.y.toFloat() in clampRange(page.height, VIEWPORT.height.toInt()),
                "$bounds: y=${offset.y} outside ${clampRange(
                    page.height,
                    VIEWPORT.height.toInt(),
                )}",
            )
        }
    }
}

private fun Size.toIntSize() = IntSize(width.roundToInt(), height.roundToInt())
