package com.jpishimwe.yatta.model

/**
 * The kind of diagnostic event a [CrashLogEntry] represents — either something our own
 * `Thread.UncaughtExceptionHandler` caught directly ([UncaughtException]), or something only
 * `android.app.ApplicationExitInfo` can see ([Anr] / [NativeCrash] / [LowMemory] /
 * [ExcessiveResource]). [UserReport] is reserved for the user-initiated report sheet
 * (crash-visibility-plan Layer 6+, #41 — not built yet); the enum already carries it because
 * [CrashLogEntry.kind] round-trips through the shared on-disk header
 * (`data/crash/CrashLogStore.kt`) by serializing to its own [Enum.name], so adding the case now
 * avoids a later on-disk format change.
 */
enum class CrashLogKind {
    UncaughtException,
    Anr,
    NativeCrash,
    LowMemory,
    ExcessiveResource,
    UserReport,
}

/**
 * One row in the Diagnostics viewer — either a handler-written crash record backed by a file in
 * `filesDir/crash-logs/` (`id` is that file's name, `filePath` its absolute path), or an OS-retained
 * `ApplicationExitInfo` event (no file: `filePath` is `null`).
 *
 * [fullText] is the expanded-row trace. A file-backed entry leaves this `null` until
 * `CrashLogStore.read(id)` loads it lazily on expand; an ExitInfo-sourced entry has no file to
 * re-read from, so `AppExitReader` populates it directly at mapping time.
 */
data class CrashLogEntry(
    val id: String,
    val timestampMillis: Long,
    val kind: CrashLogKind,
    val title: String,
    val subtitle: String,
    val filePath: String?,
    val fullText: String?,
)
