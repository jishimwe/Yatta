package com.jpishimwe.yatta.model

/**
 * A frozen snapshot of "what I was looking at when I noticed the bug" (crash-visibility-plan
 * Approach, #41) — captured once, at the moment the reader's **Report a problem** row is tapped
 * (`ui/reader/ReaderScreenContent.kt`'s `LoadedReader`), from `ReaderUiState.Loaded` +
 * `currentWindowAdaptiveInfo()`. Plain data, no Android/`Context` dependency, so `CrashLogStore`
 * (pure JVM) can format it into a report body with no platform imports.
 *
 * A `null` [ReportContext] end-to-end (not any field here) is how a report opened from the
 * Diagnostics screen — no comic open — omits the whole context section (task 18/20).
 *
 * App version is deliberately absent: the shared device/build header every report already carries
 * (`versionName`/`versionCode`/`buildType`/`gitSha`, `di/CrashModule.kt`) already satisfies that
 * part of #41's spec — repeating it here would just duplicate the one field every report already
 * has for free.
 */
data class ReportContext(
    /** `ReaderUiState.Loaded.seriesVolumeLabel` — `null` when the comic has no library record
     * (the same fallback `PageActionsSheet`'s own identity header already uses). */
    val comicLabel: String?,
    val readingMode: String,
    /** 0-based, mirroring `ReaderUiState.Loaded.currentPage` — [toReportSection] renders it
     * 1-based, matching every other page count already shown in this app's UI. */
    val pageIndex: Int,
    val pageCount: Int,
    val direction: String,
    val windowWidthSizeClass: String,
    /** `PageFilterSpec.toReportString()` — `"None"` for the overwhelmingly common identity spec
     * rather than its own ~130-char all-defaults `toString()` (see that function's own doc). */
    val filterSpec: String,
)

/**
 * The `## Context` section body shared verbatim by `CrashLogStore.writeReport` (the persisted,
 * shareable report) and `ReportProblemViewModel`'s GitHub URL builder (task 18) — one formatter,
 * not two hand-rolled copies that could drift apart.
 */
fun ReportContext.toReportSection(): String =
    buildString {
        append("Comic: ").append(comicLabel ?: "(none)").append('\n')
        append("Reading mode: ").append(readingMode).append('\n')
        append("Page: ")
            .append(pageIndex + 1)
            .append(" of ")
            .append(pageCount)
            .append('\n')
        append("Direction: ").append(direction).append('\n')
        append("Window width: ").append(windowWidthSizeClass).append('\n')
        append("Filters: ").append(filterSpec)
    }
