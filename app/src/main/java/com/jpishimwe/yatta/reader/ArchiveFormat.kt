package com.jpishimwe.yatta.reader

/** Archive container identified by its leading bytes, independent of the (often-wrong) extension. */
enum class ArchiveFormat {
    /** A ZIP-based container — the CBZ path Phase 1 reads. */
    Zip,

    /** A RAR archive (CBR content). Recognised here; actually read in Phase 5. */
    Rar,

    /** A 7z archive (CB7 content). Recognised here; actually read in Phase 5. */
    SevenZip,

    /** A PDF document. Recognised here; actually read in Phase 1b. */
    Pdf,
}

/**
 * Detect the container from its first bytes, ignoring the file extension — "respects your files".
 * A `.cbz` is frequently a mislabelled RAR; sniffing lets a real ZIP open regardless of extension
 * **and** lets the reader say "not supported yet" for RAR/7z instead of failing as a broken ZIP.
 *
 * Returns `null` when the header is too short or unrecognised, so the caller can fall back to the
 * extension / MIME type.
 */
fun archiveFormatFromMagic(header: ByteArray?): ArchiveFormat? {
    if (header == null || header.size < 4) return null
    return when {
        // "PK" — covers local-file, empty, and spanned ZIP signatures (50 4B …).
        header.matches(0x50, 0x4B) -> ArchiveFormat.Zip
        // "Rar!" — RAR 1.5–4.x and RAR5 both start with these four bytes.
        header.matches(0x52, 0x61, 0x72, 0x21) -> ArchiveFormat.Rar
        header.matches(0x37, 0x7A, 0xBC, 0xAF) -> ArchiveFormat.SevenZip
        // "%PDF"
        header.matches(0x25, 0x50, 0x44, 0x46) -> ArchiveFormat.Pdf
        else -> null
    }
}

private fun ByteArray.matches(vararg signature: Int): Boolean =
    size >= signature.size && signature.withIndex().all { (i, b) -> this[i] == b.toByte() }
