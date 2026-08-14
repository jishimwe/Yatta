package com.jpishimwe.yatta.data.crash

import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

private const val DEFAULT_TAIL_LINES = 200
private const val WAIT_TIMEOUT_MILLIS = 2_000L
private const val LOGCAT_BINARY = "/system/bin/logcat"

/**
 * Best-effort tail of this process's own recent logcat output (crash-visibility-plan Layer 6,
 * #41) — appended to a persisted user report and its Share text, **never** to the GitHub
 * `ACTION_VIEW` URL (`ReportProblemViewModel`, task 18 — that URL is capped ~8 KB).
 *
 * Isolated behind its own small seam ([processRunner]) rather than folded into [CrashLogStore]
 * (crash-visibility-plan Approach): shelling out to `logcat` is the one piece of this feature with
 * real device risk (OEM `Runtime.exec`/`ProcessBuilder` sandboxing varies, with no precedent
 * elsewhere in this codebase). Every failure mode — a throw, a missing binary, or a hang past
 * [WAIT_TIMEOUT_MILLIS] — degrades to `null`, never to a failed report write.
 *
 * [processRunner] is `internal`, not `private`, purely so [LogTailReaderTest] can substitute a
 * fake that never shells out for real; the real [Inject] constructor below is the only one Dagger
 * ever sees (it does not understand Kotlin default parameter values on an `@Inject` constructor,
 * so a defaulted parameter there would fail the graph rather than fall back quietly).
 */
@Singleton
class LogTailReader internal constructor(
    private val processRunner: (List<String>) -> Process,
) {
    @Inject
    constructor() : this(::launchLogcatProcess)

    /**
     * The last [lines] lines of this process's own logcat output, or `null` on any failure. No
     * `READ_LOGS` manifest permission is needed: a regular (non-privileged) app only sees logcat
     * entries tagged to its own UID by default. `-t lines` is applied *after* `--pid`, so [lines]
     * means lines from this process specifically, not raw buffer lines filtered down to near
     * nothing.
     *
     * Drains stdout fully before checking [waitTimeoutMillis] — `redirectErrorStream` on the
     * launched process means stderr can never fill unread and deadlock the pipe. A `false`
     * (timeout) result from [Process.waitFor] forcibly destroys the process and returns `null`
     * rather than leaving a zombie or blocking the caller indefinitely (Open question 5 — some OEM
     * builds sandbox `exec` entirely; every path here degrades to `null`, confirmed on the
     * developer's own device during Verification rather than blocking this plan on it).
     */
    suspend fun tail(
        lines: Int = DEFAULT_TAIL_LINES,
        waitTimeoutMillis: Long = WAIT_TIMEOUT_MILLIS,
    ): String? =
        runCatching {
            val pid = android.os.Process.myPid()
            val process =
                processRunner(
                    listOf(LOGCAT_BINARY, "-d", "-t", lines.toString(), "--pid", pid.toString()),
                )
            val output = process.inputStream.bufferedReader().use { it.readText() }
            if (!process.waitFor(waitTimeoutMillis, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly()
                null
            } else {
                output
            }
        }.getOrNull()
}

/** The real process launch (absolute path — a stripped `PATH` would otherwise silently fail to
 * launch a bare `"logcat"`). */
private fun launchLogcatProcess(command: List<String>): Process =
    ProcessBuilder(command).redirectErrorStream(true).start()
