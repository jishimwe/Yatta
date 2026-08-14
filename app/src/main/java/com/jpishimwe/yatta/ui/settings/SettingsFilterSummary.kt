package com.jpishimwe.yatta.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.model.PageFilterSpec
import com.jpishimwe.yatta.ui.reader.filterValueLabel

/**
 * The Settings sheet's one-line stand-in for the reader's own filter panel (D3, #33) — read-only,
 * so it must describe [spec] using exactly the vocabulary the panel itself uses, never a second
 * formatting of the same fields. Reuses the panel's own `filter_*` labels (`PageFilterSection.kt`)
 * and [filterValueLabel] (`PageFilterFormat.kt`) rather than reformatting percentages a second way.
 *
 * One entry per active field, in the panel's own top-to-bottom order (numeric adjustments, then the
 * boolean toggles), joined with `", "` — the same separator `ComicDetail.kt`'s genre join and
 * `MetadataApplier.kt`'s genre join use for a flat field list, not `" · "`, which this codebase
 * reserves for independent facts (`publisher · year`), not variations on one setting.
 */
@Composable
internal fun pageFilterDefaultSummary(spec: PageFilterSpec): String {
    if (spec == PageFilterSpec.None) return stringResource(R.string.settings_filter_default_none)

    val parts =
        buildList {
            if (spec.grayscale) add(stringResource(R.string.filter_grayscale))
            if (spec.sepia) add(stringResource(R.string.filter_sepia))
            if (spec.brightness != 0f) {
                add(
                    "${stringResource(R.string.filter_brightness)} " +
                        filterValueLabel(spec.brightness, bipolar = true),
                )
            }
            if (spec.contrast != 0f) {
                add(
                    "${stringResource(R.string.filter_contrast)} " +
                        filterValueLabel(spec.contrast, bipolar = true),
                )
            }
            if (spec.saturation != 0f) {
                add(
                    "${stringResource(R.string.filter_saturation)} " +
                        filterValueLabel(spec.saturation, bipolar = true),
                )
            }
            if (spec.denoise != 0f) {
                add(
                    "${stringResource(R.string.filter_denoise)} " +
                        filterValueLabel(spec.denoise, bipolar = false),
                )
            }
            if (spec.sharpen) add(stringResource(R.string.filter_sharpen))
            if (spec.autoCrop) add(stringResource(R.string.filter_auto_crop))
        }
    return parts.joinToString(", ")
}
