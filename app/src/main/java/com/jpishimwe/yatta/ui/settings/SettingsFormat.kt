package com.jpishimwe.yatta.ui.settings

import java.util.Locale
import kotlin.math.roundToInt

private const val KB = 1024.0
private const val MB = KB * 1024
private const val GB = MB * 1024

/**
 * Formats a byte count for the settings sheet's storage row (`0 B`, `488 KB`, `148 MB`, `2.3 GB`).
 * Pure so it's unit-testable without Compose.
 */
fun formatBytes(bytes: Long): String =
    when {
        bytes < KB -> "$bytes B"
        bytes < MB -> "${(bytes / KB).roundToInt()} KB"
        bytes < GB -> "${(bytes / MB).roundToInt()} MB"
        else -> String.format(Locale.US, "%.1f GB", bytes / GB)
    }
