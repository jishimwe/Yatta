package com.jpishimwe.yatta.reader.source

/** Image file extensions a comic page may use. Decoding capability is the engine's concern. */
private val IMAGE_EXTENSIONS =
    setOf("jpg", "jpeg", "png", "gif", "webp", "avif", "bmp", "heif", "heic", "jxl")

/** True if [name] looks like an image entry (by extension), ignoring path and case. */
fun isImageName(name: String): Boolean {
    val dot = name.lastIndexOf('.')
    if (dot < 0 || dot == name.length - 1) return false
    return name.substring(dot + 1).lowercase() in IMAGE_EXTENSIONS
}

/**
 * True if [name] — a single entry name, or a `/`-separated relative path for a nested one — has a
 * hidden or system path segment: a dotfile/dot-directory (`.thumbnails`, `.DS_Store`) or a
 * `__MACOSX` resource-fork directory (left behind by zip tools on macOS). Folder comics ignore
 * these at every level, not just the leaf, so a hidden *directory* is skipped wholesale rather than
 * merely excluding its own direct children.
 */
fun hasHiddenOrSystemSegment(name: String): Boolean =
    name.split('/').any { it.startsWith(".") || it == "__MACOSX" }

/**
 * Natural ("human") order so `page1, page2, page10` sort correctly instead of `page1, page10, page2`.
 * Compares digit runs numerically and other runs lexicographically (case-insensitive). Pure JVM.
 */
object NaturalOrderComparator : Comparator<String> {
    override fun compare(
        a: String,
        b: String,
    ): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val (na, ni) = readNumber(a, i)
                val (nb, nj) = readNumber(b, j)
                val cmp = na.compareTo(nb)
                if (cmp != 0) return cmp
                i = ni
                j = nj
            } else {
                val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return (a.length - i).compareTo(b.length - j)
    }

    /** Reads the digit run starting at [start], returning (value, indexAfterRun). Leading zeros ignored. */
    private fun readNumber(
        s: String,
        start: Int,
    ): Pair<Long, Int> {
        var idx = start
        while (idx < s.length && s[idx] == '0') idx++ // skip leading zeros
        var value = 0L
        var digits = 0
        var k = idx
        while (k < s.length && s[k].isDigit() && digits < 18) {
            value = value * 10 + (s[k] - '0')
            k++
            digits++
        }
        // Advance past any remaining digits (pathologically long numbers) without overflowing.
        while (k < s.length && s[k].isDigit()) k++
        return value to k
    }
}
