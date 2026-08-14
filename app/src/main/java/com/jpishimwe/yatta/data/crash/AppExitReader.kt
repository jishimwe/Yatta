package com.jpishimwe.yatta.data.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import com.jpishimwe.yatta.model.CrashLogEntry
import com.jpishimwe.yatta.model.CrashLogKind
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The OS retains only a small bounded history per package (informally ~16 entries) — this just
 * needs to comfortably cover that, not act as a real cap (crash-visibility-plan Approach). Read
 * lazily when the viewer opens, not at startup. */
private const val MAX_EXIT_INFOS = 32

/** Deliberately excludes [ApplicationExitInfo.REASON_CRASH] (JVM) — `CrashLogStore.writeCrash`
 * already logs that with a full Kotlin stack trace, so the two sources never duplicate an event. */
private val RELEVANT_EXIT_REASONS =
    setOf(
        ApplicationExitInfo.REASON_ANR,
        ApplicationExitInfo.REASON_CRASH_NATIVE,
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
    )

/** Technical/debug labels, not user-facing prose — like the reader's own format identifiers (e.g.
 * `mimeTypeForComicFormat`'s `"PDF"`), these name a platform concept ("ANR") that doesn't get
 * localized. The Diagnostics screen separately renders a translated kind chip alongside this. */
private fun titleFor(kind: CrashLogKind): String =
    when (kind) {
        CrashLogKind.Anr -> "ANR"
        CrashLogKind.NativeCrash -> "Native crash"
        CrashLogKind.LowMemory -> "Low memory"
        CrashLogKind.ExcessiveResource -> "Excessive resource usage"
        CrashLogKind.UncaughtException, CrashLogKind.UserReport -> "Exit"
    }

/**
 * Reads ANR/native-crash/low-memory/excessive-resource history via
 * [ActivityManager.getHistoricalProcessExitReasons] (API 30, safe at min SDK 34) — the half of
 * diagnostic visibility a JVM `Thread.UncaughtExceptionHandler` can never see.
 *
 * Unlike [CrashLogStore], stays `Context`-injected directly — but the filtering/mapping logic is
 * split into pure, `ActivityManager`-free top-level functions ([selectExitEntries],
 * [ApplicationExitInfo.toCrashLogEntry]) so it stays separately testable without mocking
 * `ActivityManager`/`Context` (`AppExitReaderTest`).
 */
@Singleton
class AppExitReader
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        /** [since] is `CrashLogStore.clearWatermarkMillis()`, threaded in by the merge helper — an
         * event at or before it is hidden, since there is no API to delete an entry from the OS's
         * own exit-reason history (the clear-watermark rationale, Approach). */
        suspend fun recentEvents(since: Long = 0L): List<CrashLogEntry> {
            val activityManager =
                context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val infos =
                activityManager.getHistoricalProcessExitReasons(
                    context.packageName,
                    0,
                    MAX_EXIT_INFOS,
                )
            return selectExitEntries(infos, since)
        }
    }

/** Pure: filters to the reasons this app surfaces and drops anything at or before [since], then
 * maps each survivor. This is what `AppExitReaderTest` exercises directly, with no
 * `ActivityManager`/`Context` involved. */
fun selectExitEntries(
    infos: List<ApplicationExitInfo>,
    since: Long,
): List<CrashLogEntry> =
    infos
        .asSequence()
        .filter { it.reason in RELEVANT_EXIT_REASONS }
        .filter { it.timestamp > since }
        .map { it.toCrashLogEntry() }
        .toList()

/** [ApplicationExitInfo.getTraceInputStream] is a **plain-text** thread dump for
 * [ApplicationExitInfo.REASON_ANR] but a **protobuf tombstone** for
 * [ApplicationExitInfo.REASON_CRASH_NATIVE] — reading the latter as text would just be garbage, so
 * only the ANR branch attempts it; native (and every other reason) falls back to
 * [ApplicationExitInfo.getDescription] directly. The platform contract only says a trace is
 * "typically" available (a process killed early may have none), so the ANR branch still
 * null-guards — and IOException-guards — the read rather than assuming it is always present. */
fun ApplicationExitInfo.toCrashLogEntry(): CrashLogEntry {
    val kind =
        when (reason) {
            ApplicationExitInfo.REASON_ANR -> CrashLogKind.Anr
            ApplicationExitInfo.REASON_CRASH_NATIVE -> CrashLogKind.NativeCrash
            ApplicationExitInfo.REASON_LOW_MEMORY -> CrashLogKind.LowMemory
            else -> CrashLogKind.ExcessiveResource
        }
    val fullText =
        if (kind == CrashLogKind.Anr) {
            readAnrTrace() ?: description.orEmpty()
        } else {
            description.orEmpty()
        }
    return CrashLogEntry(
        id = "exit-$pid-$timestamp",
        timestampMillis = timestamp,
        kind = kind,
        title = titleFor(kind),
        subtitle = description.orEmpty(),
        filePath = null,
        fullText = fullText,
    )
}

private fun ApplicationExitInfo.readAnrTrace(): String? =
    runCatching { traceInputStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
