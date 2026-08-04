package com.jpishimwe.yatta.ui.reader

import android.graphics.RuntimeShader
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.model.needsRenderEffect
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The reader's spatial (denoise/sharpen) half of [PageFilterSpec] — everything that needs a
 * `graphicsLayer` [RenderEffect] rather than telephoto's per-tile `colorFilter`
 * (see [needsRenderEffect]/`ui.reader.ReaderPage`).
 */
private const val SHARPEN_CONTENT_UNIFORM = "content"
private const val SHARPEN_SIZE_UNIFORM = "size"
private const val DENOISE_RADIUS_SCALE = 6f

/**
 * Laplacian unsharp mask: `edge = 4*center - sum(4 neighbours)`, then `result = center + edge * 0.5`.
 * `size` clamps the sample coordinates at the layer's bounds so edge pixels don't sample outside the
 * content. Declared `content`/`size` uniform names must match [SHARPEN_CONTENT_UNIFORM] /
 * [SHARPEN_SIZE_UNIFORM].
 */
private const val SHARPEN_AGSL = """
    uniform shader content;
    uniform float2 size;

    half4 main(float2 fragCoord) {
        half4 c = content.eval(fragCoord);
        half4 n = content.eval(clamp(fragCoord + float2(0.0, -1.0), float2(0.0), size));
        half4 s = content.eval(clamp(fragCoord + float2(0.0, 1.0), float2(0.0), size));
        half4 w = content.eval(clamp(fragCoord + float2(-1.0, 0.0), float2(0.0), size));
        half4 e = content.eval(clamp(fragCoord + float2(1.0, 0.0), float2(0.0), size));
        half4 edge = c * 4.0 - (n + s + w + e);
        half4 result = c + edge * 0.5;
        return half4(clamp(result.rgb, 0.0, 1.0), c.a);
    }
"""

/**
 * Holds the compiled AGSL sharpen shader. `RuntimeShader`'s parse/compile step is ~50 ms, so this is
 * a Hilt [Singleton] to pay that cost once at injection, never in a draw pass
 * (phase5-remainder-plan §4.2).
 */
@Singleton
class SharpenShader
    @Inject
    constructor() {
        val runtimeShader: RuntimeShader = RuntimeShader(SHARPEN_AGSL)
    }

/**
 * The compiled sharpen [RuntimeShader] for the current reader session — threaded down from
 * [ReaderScreen] via [androidx.compose.runtime.CompositionLocalProvider] in `LoadedReader` instead
 * of a parameter on every intermediate reader composable (`SinglePager`/`SpreadPager`/…). `null`
 * outside a reader (previews, tests); denoise still works without it, only [PageFilterSpec.sharpen]
 * needs it.
 */
val LocalSharpenShader = compositionLocalOf<RuntimeShader?> { null }

/**
 * Builds the composed denoise/sharpen [RenderEffect] for [spec], or `null` if neither is on (see
 * [needsRenderEffect]) — callers should only attach a `graphicsLayer` at all when this is non-null,
 * since an always-attached layer costs a render node even at identity.
 *
 * [size] re-uniforms the sharpen shader's `size` uniform on every resize without recompiling it —
 * pass `GraphicsLayerScope.size` from inside the `graphicsLayer` block.
 *
 * Denoise alone uses Compose's own [BlurEffect]. Sharpen has no Compose wrapper (it's a raw AGSL
 * `RuntimeShader`), so it — and the denoise+sharpen chain — goes through the native
 * `android.graphics.RenderEffect` chain and is converted back via [asComposeRenderEffect] once, at
 * the end.
 */
internal fun buildRenderEffect(
    spec: PageFilterSpec,
    size: Size,
    sharpenShader: RuntimeShader?,
): RenderEffect? {
    if (!spec.needsRenderEffect()) return null

    val blur =
        if (spec.denoise > 0f) {
            val radius = spec.denoise * DENOISE_RADIUS_SCALE
            BlurEffect(radiusX = radius, radiusY = radius, edgeTreatment = TileMode.Clamp)
        } else {
            null
        }

    if (!spec.sharpen || sharpenShader == null) return blur

    sharpenShader.setFloatUniform(SHARPEN_SIZE_UNIFORM, size.width, size.height)
    val sharpenNative =
        android.graphics.RenderEffect.createRuntimeShaderEffect(
            sharpenShader,
            SHARPEN_CONTENT_UNIFORM,
        )
    val chained =
        if (blur != null) {
            android.graphics.RenderEffect.createChainEffect(
                sharpenNative,
                blur.asAndroidRenderEffect(),
            )
        } else {
            sharpenNative
        }
    return chained.asComposeRenderEffect()
}
