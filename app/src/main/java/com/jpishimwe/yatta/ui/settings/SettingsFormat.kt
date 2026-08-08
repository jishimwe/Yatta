package com.jpishimwe.yatta.ui.settings

import java.util.Locale
import kotlin.math.roundToInt

private const val KB = 1024.0
private const val MB = KB * 1024
private const val GB = MB * 1024

/**
 * The four unit labels [formatBytes] appends. Resolved by the caller via `stringResource()` (N9: no
 * hardcoded strings) rather than baked into this file, which is what keeps [formatBytes] a pure,
 * `Context`-free function — `android.text.format.Formatter.formatFileSize` gives the same
 * localisation for free but needs a `Context`, and threading one through here would cost the
 * pure-function/unit-test property this file exists for.
 */
data class ByteUnitLabels(
    val bytes: String,
    val kilobytes: String,
    val megabytes: String,
    val gigabytes: String,
)

/**
 * Formats a byte count for the settings sheet's storage rows (`0 B`, `488 KB`, `148 MB`, `2.3 GB`).
 * [locale] governs both digit grouping and the decimal separator in every branch — previously only
 * the GB branch was locale-aware at all (N9) — and defaults to the device's current locale; tests
 * pass an explicit one so assertions aren't at the mercy of the JVM's default locale.
 */
fun formatBytes(
    bytes: Long,
    units: ByteUnitLabels,
    locale: Locale = Locale.getDefault(),
): String =
    when {
        bytes < KB -> String.format(locale, "%,d %s", bytes, units.bytes)
        bytes < MB -> String.format(locale, "%,d %s", (bytes / KB).roundToInt(), units.kilobytes)
        bytes < GB -> String.format(locale, "%,d %s", (bytes / MB).roundToInt(), units.megabytes)
        else -> String.format(locale, "%,.1f %s", bytes / GB, units.gigabytes)
    }
