package com.jpishimwe.yatta.data.metadata

import java.text.Normalizer

object TextNormalizer {
    fun fold(s: String): String {
        if (s.isBlank()) return ""

        // 1. NFKD decompose (converts full-width to half-width and separates diacritics)
        val nfkd = Normalizer.normalize(s, Normalizer.Form.NFKD)

        // 2. Strip diacritics / combining marks
        val noDiacritics = nfkd.replace(Regex("""\p{M}+"""), "")

        // 3. Lowercase & replace & with and
        val lower = noDiacritics.lowercase().replace("&", "and")

        // 4. Replace non-alphanumeric characters with spaces
        val alphanumeric = lower.replace(Regex("""[^a-z0-9]+"""), " ")

        // 5. Trim and collapse multiple spaces
        return alphanumeric.trim().replace(Regex("""\s+"""), " ")
    }
}
