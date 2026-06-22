package com.jpishimwe.yatta.reader.source

import java.nio.channels.SeekableByteChannel

/**
 * Opens a fresh **seekable** channel over a comic archive. Implementations own cleanup: closing the
 * returned channel must release every underlying resource (e.g. the SAF `ParcelFileDescriptor`).
 *
 * This is the seam that keeps [ZipComicSource] Android-free and unit-testable: production wraps a SAF
 * `content://` PFD, tests open a real file via `Files.newByteChannel`.
 */
fun interface SeekableChannelOpener {
    fun open(): SeekableByteChannel
}
