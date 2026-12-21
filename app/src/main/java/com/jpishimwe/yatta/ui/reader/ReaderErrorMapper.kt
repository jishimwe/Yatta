package com.jpishimwe.yatta.ui.reader

import com.jpishimwe.yatta.R
import com.jpishimwe.yatta.data.scan.VolumeAvailability
import com.jpishimwe.yatta.reader.ComicInput
import com.jpishimwe.yatta.reader.UnsupportedComicFormatException
import java.io.FileNotFoundException

/**
 * The message for a failed open. [input] matters as much as [error]: the most common
 * "can't reach it" cause — the drive is out — cannot be recognised from the exception at
 * all, only from the state of the volume (#47).
 */
internal fun readerErrorMessageFor(
    error: Throwable,
    input: ComicInput,
    volumeAvailability: VolumeAvailability,
): Int =
    when {
        error is UnsupportedComicFormatException && error.isRar5 ->
            R.string.reader_error_rar5
        error is UnsupportedComicFormatException -> R.string.reader_error_unsupported
        // The library rows survive an uninstall/restore, a revoked grant, an unmounted
        // volume and a moved folder; the file behind them does not. Every comic then fails
        // here, and reporting the generic "couldn't open" gives the user nothing to act on
        // — name the cause and point at the one place that can fix it.
        // See [[saf-grant-recovery-plan]].
        error is SecurityException -> R.string.reader_error_no_access
        // Asked of the platform, not of the exception. An ejected volume surfaces as
        // `IllegalArgumentException: Failed to determine if … is child of …` whose remote
        // FileNotFoundException has been flattened into the *message* by
        // DatabaseUtils.readExceptionFromParcel — no cause is set, so there is nothing in
        // the chain to match on. Verified on device.
        !volumeAvailability.isMounted(input.uri) -> R.string.reader_error_volume_gone
        // Volume is present, so the document itself is gone — deleted, renamed, or moved
        // since the scan. Here the exception *is* the evidence.
        error.hasCauseOfType<FileNotFoundException>() ->
            R.string.reader_error_unreachable
        else -> R.string.reader_error_open_failed
    }

/**
 * Whether [T] appears anywhere in this throwable's cause chain, itself included.
 *
 * `ContentResolver` reports a provider's failure by rebuilding it from a parcel, which routinely
 * wraps the meaningful exception in a shallower one — so the *top* type is not reliably the type
 * that says what went wrong. Guards against a self-referential chain, which `initCause` permits.
 */
internal inline fun <reified T : Throwable> Throwable.hasCauseOfType(): Boolean {
    var current: Throwable? = this
    val seen = mutableSetOf<Throwable>()
    while (current != null && seen.add(current)) {
        if (current is T) return true
        current = current.cause
    }
    return false
}
