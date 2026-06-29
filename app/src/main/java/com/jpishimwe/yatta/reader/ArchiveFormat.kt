package com.jpishimwe.yatta.reader

/** Archive container identified by its leading bytes (or extension for TAR), independent of the (often-wrong) file extension. */
enum class ArchiveFormat {
    /** A ZIP-based container — the CBZ path Phase 1 reads. */
    Zip,

    /** A RAR 1.5–4.x archive (CBR content). Readable by junrar. */
    Rar,

    /** A RAR 5 archive. NOT readable in-app — user must convert externally. */
    Rar5,

    /** A 7z archive (CB7 content). Read by Commons Compress SevenZFile. */
    SevenZip,

    /** A TAR archive (CBT content). Detected by extension (.cbt/.tar); no reliable magic. */
    Tar,

    /** A PDF document. */
    Pdf,
}

/**
 * Detect the container from its first bytes, ignoring the file extension — "respects your files".
 * A `.cbz` is frequently a mislabelled RAR; sniffing lets a real ZIP open regardless of extension
 * **and** lets the reader say "not supported" for RAR/7z instead of failing as a broken ZIP.
 *
 * TAR has no reliable leading magic (the `ustar` signature sits at offset 257, past the 8-byte
 * sniff) — TAR detection falls through to extension in [ComicSourceFactory.detectArchiveFormat].
 * This function never returns [ArchiveFormat.Tar].
 *
 * RAR4 vs RAR5 discrimination uses byte index 6 of the 8 bytes already read by the factory:
 * - `52 61 72 21 1A 07 00` → RAR 1.5–4.x ([ArchiveFormat.Rar], readable by junrar)
 * - `52 61 72 21 1A 07 01 00` → RAR 5 ([ArchiveFormat.Rar5], unreadable — convert externally)
 * A RAR header shorter than 7 bytes is treated as [ArchiveFormat.Rar] (junrar will surface the error).
 *
 * Returns `null` when the header is too short or unrecognised, so the caller can fall back to the
 * extension / MIME type.
 */
fun archiveFormatFromMagic(header: ByteArray?): ArchiveFormat? {
    if (header == null || header.size < 4) return null
    return when {
        // "PK" — covers local-file, empty, and spanned ZIP signatures (50 4B …).
        header.matches(0x50, 0x4B) -> ArchiveFormat.Zip
        // "Rar!" — RAR 1.5–4.x and RAR5 both start with these four bytes; discriminate at byte 6.
        header.matches(0x52, 0x61, 0x72, 0x21) ->
            when {
                header.size >= 7 && header[6] == 0x01.toByte() -> ArchiveFormat.Rar5
                else -> ArchiveFormat.Rar
            }
        header.matches(0x37, 0x7A, 0xBC, 0xAF) -> ArchiveFormat.SevenZip
        // "%PDF"
        header.matches(0x25, 0x50, 0x44, 0x46) -> ArchiveFormat.Pdf
        else -> null
    }
}

private fun ByteArray.matches(vararg signature: Int): Boolean =
    size >= signature.size && signature.withIndex().all { (i, b) -> this[i] == b.toByte() }
