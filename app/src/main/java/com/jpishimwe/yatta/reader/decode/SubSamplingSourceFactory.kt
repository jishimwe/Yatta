package com.jpishimwe.yatta.reader.decode

import me.saket.telephoto.subsamplingimage.SubSamplingImageSource
import okio.Path.Companion.toPath
import java.io.File

/**
 * Builds the telephoto [SubSamplingImageSource] a page is displayed through. Isolated behind an
 * interface so the engine sources stay unit-testable (tests inject a fake) — this is the **only**
 * Android/telephoto-coupled line in the page-resolution path.
 */
fun interface SubSamplingSourceFactory {
    fun create(file: File): SubSamplingImageSource
}

/** Production factory: a file-backed telephoto source over the extracted page in the disk cache. */
class FileSubSamplingSourceFactory : SubSamplingSourceFactory {
    override fun create(file: File): SubSamplingImageSource =
        SubSamplingImageSource.file(file.path.toPath())
}
