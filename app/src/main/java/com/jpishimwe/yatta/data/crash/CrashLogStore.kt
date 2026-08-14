package com.jpishimwe.yatta.data.crash

import com.jpishimwe.yatta.model.CrashLogEntry
import com.jpishimwe.yatta.model.CrashLogKind
import com.jpishimwe.yatta.model.ReportContext
import com.jpishimwe.yatta.model.toReportSection
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/** Separates the shared line-oriented header from the free-form body every written file carries
 * (`Kind:`/`Title:`/`Subtitle:`/`Timestamp:`/`Device:`, then this line, then the body). */
private const val HEADER_BODY_SEPARATOR = "\n---\n"

/**
 * Bounded, ring-buffer disk store of crash records, one file per event in [crashDir]
 * (`filesDir/crash-logs/`, never `cacheDir` — must survive Settings' "Clear caches" action).
 *
 * Pure JVM (`java.io.File`) so it is unit-testable against a temp dir with no Android `Context`,
 * mirroring `reader/decode/PageExtractionCache`'s split: this class takes plain data (a [File], a
 * pre-resolved [deviceInfo] string), and a Hilt `@Provides` (`di/CrashModule.kt`) resolves the
 * platform bits — `context.filesDir`, `Build.*`, `BuildConfig.*` — exactly once, outside this class.
 *
 * Every written file shares **one line-oriented header** — `Kind:` / `Title:` / `Subtitle:` /
 * `Timestamp:` / `Device:`, then a `---` separator, then the free-form body — written and parsed by
 * the same code path here, so [list] and a future report writer read headers the identical way
 * rather than through two hand-rolled parsers.
 */
class CrashLogStore(
    private val crashDir: File,
    private val deviceInfo: String,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    init {
        crashDir.mkdirs()
    }

    /** A marker file, never matched by [isDiagnosticFile] — see [deleteAll]. */
    private val watermarkFile = File(crashDir, ".cleared-at")

    /**
     * **Synchronous, allocation-light**: the process may be dying when this runs. Builds the shared
     * header (`Kind: UncaughtException`, `Title`/`Subtitle` from the exception's class/message,
     * [clock] timestamp, [deviceInfo]) plus `throwable.stackTraceToString()` (includes the causal
     * chain) as the body, prefixed with the crashing thread's name for a report that otherwise
     * carries no indication of which thread died. Writes `crash-<timestamp>.txt`, then [trim]s the
     * ring buffer.
     *
     * May throw (disk full, a dying process failing an allocation, …) — deliberately does **not**
     * catch its own errors. Exactly one layer owns the try/catch around this call: [buildCrashHandler]
     * — see that function's KDoc for why a second swallow layer here would make that one untestable.
     */
    fun writeCrash(
        thread: Thread,
        throwable: Throwable,
    ): File {
        val timestamp = clock()
        val title = throwable::class.simpleName ?: throwable.javaClass.name
        val subtitle = throwable.message.orEmpty()
        val body = "Thread: ${thread.name}\n\n" + throwable.stackTraceToString()
        val file = File(crashDir, "crash-$timestamp.txt")
        file.writeText(
            header(
                kind = CrashLogKind.UncaughtException,
                title = title,
                subtitle = subtitle,
                timestamp = timestamp,
            ) +
                body,
        )
        trim()
        return file
    }

    /**
     * Runs on a live, healthy process from `IoDispatcher` — ordinary suspend I/O, **not** subject
     * to [writeCrash]'s allocation-light/synchronous discipline (crash-visibility-plan Approach:
     * that discipline exists for a *dying* process; a report is composed from a live UI on a
     * coroutine, same as `PageThumbnailStore` or `CbzMetadataWriter`).
     *
     * Builds the same shared [header] as [writeCrash] (`Kind: UserReport`, `Title:` = [title],
     * `Subtitle:` = [description]'s first line via [sanitizeHeaderLine]), then a body of
     * [description], a `## Context` section only when [context] is non-null, and a `## Recent log
     * lines` section only when [logTail] is non-null. Writes `report-<timestamp>.txt` — unless
     * [file] is supplied, in which case that exact path is overwritten instead of a fresh one
     * being created, which is what lets `ReportProblemViewModel` (task 18) make a second exit
     * (Share, then Open on GitHub, or vice versa) overwrite the same on-disk report with
     * then-current text rather than writing a second one. Either way, [trim] runs after — without
     * this call, a report-only device that never crashes would never trim the ring buffer at all
     * (Approach: "the whole point of #41's amendment").
     */
    fun writeReport(
        title: String,
        description: String,
        context: ReportContext?,
        logTail: String?,
        file: File? = null,
    ): File {
        val timestamp = clock()
        val body =
            buildString {
                append(description)
                if (context != null) {
                    append("\n\n## Context\n")
                    append(context.toReportSection())
                }
                if (logTail != null) {
                    append("\n\n## Recent log lines\n")
                    append(logTail)
                }
            }
        val target = file ?: File(crashDir, "report-$timestamp.txt")
        target.writeText(
            header(
                kind = CrashLogKind.UserReport,
                title = title,
                subtitle = description,
                timestamp = timestamp,
            ) +
                body,
        )
        trim()
        return target
    }

    /** Parses every diagnostic file's header into a [CrashLogEntry] — the body is never read here
     * ([fullText] stays `null`); [read] loads it lazily on expand. A file whose header fails to
     * parse (corrupt/foreign content) is skipped rather than surfaced as a broken row. */
    suspend fun list(): List<CrashLogEntry> =
        diagnosticFiles().mapNotNull { file ->
            val text = runCatching { file.readText() }.getOrNull() ?: return@mapNotNull null
            val parsed = parseHeader(text) ?: return@mapNotNull null
            CrashLogEntry(
                id = file.name,
                timestampMillis = parsed.timestampMillis,
                kind = parsed.kind,
                title = parsed.title,
                subtitle = parsed.subtitle,
                filePath = file.absolutePath,
                fullText = null,
            )
        }

    /** The body only (everything after the header's `---` separator) — this is what the viewer
     * shows on expand, not the raw file (the header's fields are already shown as the collapsed
     * row's title/subtitle/kind chip). */
    fun read(id: String): String {
        val text = File(crashDir, id).readText()
        val separatorIndex = text.indexOf(HEADER_BODY_SEPARATOR)
        return if (separatorIndex >=
            0
        ) {
            text.substring(separatorIndex + HEADER_BODY_SEPARATOR.length)
        } else {
            text
        }
    }

    fun delete(id: String) {
        File(crashDir, id).delete()
    }

    /** Total bytes of every diagnostic file — not currently wired into Settings' storage total
     * (crash-logs is a separate, non-cache concern); exposed for symmetry with the other stores. */
    fun sizeBytes(): Long = diagnosticFiles().sumOf { it.length() }

    /**
     * Deletes every diagnostic file, **then** writes [clock] to [watermarkFile] — that order, and
     * [watermarkFile] living outside [isDiagnosticFile]'s predicate, matter: the sweep must never
     * delete its own marker, and the marker must never be counted as a bogus row or eviction
     * candidate. `ApplicationExitInfo` history is OS-owned with no delete API, so `AppExitReader`
     * filters against [clearWatermarkMillis] instead of this store actually being able to erase it.
     */
    fun deleteAll() {
        diagnosticFiles().forEach { it.delete() }
        watermarkFile.writeText(clock().toString())
    }

    fun clearWatermarkMillis(): Long =
        runCatching { watermarkFile.readText().trim().toLong() }.getOrDefault(0L)

    /**
     * The pure, testable seam ([CrashLogStoreTest]'s `buildCrashHandler` tests exercise this
     * directly): an [AtomicBoolean.compareAndSet] claims the write — a thread that loses the race
     * (multiple threads can crash near-simultaneously before the process actually dies) skips
     * straight to [previous] rather than racing the same file/trim logic. The winner calls
     * [writeCrash] inside the **one** `try/catch (Throwable)` in this whole path, so a failure to log
     * never masks the original crash. [previous]?.[Thread.UncaughtExceptionHandler.uncaughtException]
     * runs last, unconditionally — write-success or not, guard-won or not — because Android's
     * pre-installed default handler is what shows the crash dialog and terminates the process; skip
     * it and the app hangs (→ an ANR) instead of dying cleanly.
     */
    fun buildCrashHandler(
        previous: Thread.UncaughtExceptionHandler?,
    ): Thread.UncaughtExceptionHandler {
        val guard = AtomicBoolean(false)
        return Thread.UncaughtExceptionHandler { thread, throwable ->
            if (guard.compareAndSet(false, true)) {
                @Suppress("TooGenericExceptionCaught")
                try {
                    writeCrash(thread, throwable)
                } catch (_: Throwable) {
                    // Never let a failure to log mask the original crash or block delegation below.
                }
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    /** Sorts by the header's own `Timestamp:` (via [clock]), not `File.lastModified()` — OS mtime
     * resolution/skew (and any future restore/copy that preserves file contents but not mtime) would
     * otherwise make "newest" ambiguous for events written in quick succession, which a crash burst
     * can easily produce. A file whose header fails to parse sorts as oldest, so a corrupt entry is
     * evicted first rather than accidentally protected. */
    private fun trim() {
        val files = diagnosticFiles()
        if (files.size <= RETENTION) return
        files
            .sortedByDescending { file ->
                runCatching { file.readText() }.getOrNull()?.let(::parseHeader)?.timestampMillis
                    ?: Long.MIN_VALUE
            }.drop(RETENTION)
            .forEach { it.delete() }
    }

    private fun diagnosticFiles(): List<File> =
        crashDir.listFiles { f -> f.isFile && isDiagnosticFile(f.name) }?.toList() ?: emptyList()

    /** Matches both [writeCrash]'s `crash-*.txt` and [writeReport]'s `report-*.txt` — broadened
     * from `crash-` only (task 16) so `trim()`/`list()`/`sizeBytes()`/`deleteAll()` all pick up
     * the report population automatically, with no second retention counter or subdirectory (the
     * whole point of #41's amendment reusing this one store — see [writeReport]'s doc). */
    private fun isDiagnosticFile(name: String): Boolean =
        (name.startsWith("crash-") || name.startsWith("report-")) && name.endsWith(".txt")

    private fun header(
        kind: CrashLogKind,
        title: String,
        subtitle: String,
        timestamp: Long,
    ): String =
        buildString {
            append("Kind: ").append(kind.name).append('\n')
            append("Title: ").append(sanitizeHeaderLine(title)).append('\n')
            append("Subtitle: ").append(sanitizeHeaderLine(subtitle)).append('\n')
            append("Timestamp: ").append(timestamp).append('\n')
            append("Device: ").append(deviceInfo).append('\n')
            append("---\n")
        }

    /** The header is line-oriented, so a value that itself contains a newline (an exception message
     * can) would otherwise corrupt the next field — take the first line only. */
    private fun sanitizeHeaderLine(value: String): String = value.lineSequence().first()

    private data class ParsedHeader(
        val kind: CrashLogKind,
        val title: String,
        val subtitle: String,
        val timestampMillis: Long,
    )

    private fun parseHeader(text: String): ParsedHeader? {
        val headerLines = text.substringBefore(HEADER_BODY_SEPARATOR).lines()
        if (headerLines.size < 5) return null
        val kindName = headerLines[0].valueAfterPrefix("Kind: ") ?: return null
        val kind = runCatching { enumValueOf<CrashLogKind>(kindName) }.getOrNull() ?: return null
        val title = headerLines[1].valueAfterPrefix("Title: ") ?: return null
        val subtitle = headerLines[2].valueAfterPrefix("Subtitle: ") ?: return null
        val timestamp =
            headerLines[3].valueAfterPrefix("Timestamp: ")?.toLongOrNull() ?: return null
        // Device: is parsed for validation only — the viewer never displays it per-entry.
        headerLines[4].valueAfterPrefix("Device: ") ?: return null
        return ParsedHeader(
            kind = kind,
            title = title,
            subtitle = subtitle,
            timestampMillis = timestamp,
        )
    }

    private fun String.valueAfterPrefix(prefix: String): String? =
        if (startsWith(prefix)) removePrefix(prefix) else null

    companion object {
        /** Newest files kept on each [writeCrash]; older ones evicted by [trim]. */
        const val RETENTION = 20
    }
}
