package com.jpishimwe.yatta.reader.source

import com.github.junrar.Archive
import com.github.junrar.io.SeekableReadOnlyByteChannel
import com.github.junrar.volume.Volume
import com.github.junrar.volume.VolumeManager
import java.nio.ByteBuffer
import java.nio.channels.SeekableByteChannel

/**
 * Adapts a [SeekableByteChannel] (e.g. a SAF `ParcelFileDescriptor`'s `FileChannel`) to junrar's
 * [SeekableReadOnlyByteChannel].
 *
 * This is the whole point of reading RAR through a channel: junrar seeks the underlying file with
 * [setPosition] and reads only the header/entry bytes it needs, instead of `Archive(InputStream)`
 * buffering the **entire** archive into RAM up front (which OOMs on large CBRs).
 */
internal class SeekableChannelReadOnlyAdapter(
    private val channel: SeekableByteChannel,
) : SeekableReadOnlyByteChannel {
    private val singleByte = ByteBuffer.allocate(1)

    override fun getPosition(): Long = channel.position()

    override fun setPosition(pos: Long) {
        channel.position(pos)
    }

    override fun read(): Int {
        singleByte.clear()
        if (channel.read(singleByte) <= 0) return -1
        return singleByte.get(0).toInt() and 0xFF
    }

    override fun read(
        buffer: ByteArray,
        off: Int,
        len: Int,
    ): Int {
        if (len == 0) return 0
        return channel.read(ByteBuffer.wrap(buffer, off, len))
    }

    /**
     * Reads exactly [count] bytes unless EOF intervenes, looping over partial channel reads
     * (a [SeekableByteChannel] may return fewer bytes than requested). Returns the number actually
     * read; junrar's `RawDataIo` treats a short read as a truncated archive.
     */
    override fun readFully(
        buffer: ByteArray,
        count: Int,
    ): Int {
        val target = ByteBuffer.wrap(buffer, 0, count)
        var total = 0
        while (total < count) {
            val n = channel.read(target)
            if (n < 0) break
            total += n
        }
        return total
    }

    override fun close() {
        channel.close()
    }
}

/**
 * Single-volume [VolumeManager] backing a junrar [Archive] with a [SeekableChannelOpener]. Multi-part
 * RAR sets (`.partN.rar`) are not supported — only the first (and only) volume is provided; junrar
 * receives `null` for any further volume request, ending enumeration.
 */
internal class ChannelVolumeManager(
    private val channelOpener: SeekableChannelOpener,
) : VolumeManager {
    override fun nextVolume(
        archive: Archive,
        last: Volume?,
    ): Volume? {
        if (last != null) return null
        val channel = channelOpener.open()
        return ChannelVolume(
            archive = archive,
            channel = SeekableChannelReadOnlyAdapter(channel),
            length = channel.size(),
        )
    }
}

private class ChannelVolume(
    private val archive: Archive,
    private val channel: SeekableReadOnlyByteChannel,
    private val length: Long,
) : Volume {
    override fun getChannel(): SeekableReadOnlyByteChannel = channel

    override fun getLength(): Long = length

    override fun getArchive(): Archive = archive
}
