package com.jpishimwe.yatta.model

object ComicDisplayName {
    fun label(
        comic: Comic,
        seriesName: String?,
    ): String {
        val title = comic.title
        val sName = seriesName ?: comic.seriesName
        if (!title.isNullOrBlank() && !isRestatement(title, sName)) {
            return title
        }

        val issueNum = comic.issueNumber
        if (sName != null && issueNum != null) {
            val formattedIssue = formatIssueNumber(issueNum)
            return "$sName — Vol. $formattedIssue"
        }

        return sName ?: title ?: (issueNum?.let { "Vol. ${formatIssueNumber(it)}" }) ?: "Issue ?"
    }

    private fun isRestatement(
        title: String,
        seriesName: String?,
    ): Boolean {
        var cleaned = title.trim()
        if (seriesName != null) {
            val seriesLower = seriesName.trim().lowercase()
            val titleLower = cleaned.lowercase()
            if (titleLower.startsWith(seriesLower)) {
                cleaned = cleaned.substring(seriesLower.length)
            } else if (titleLower.endsWith(seriesLower)) {
                cleaned = cleaned.substring(0, cleaned.length - seriesLower.length)
            }
        }

        // Remove common symbols / punctuation
        cleaned = cleaned.replace(Regex("""[-–—,_:.#\(\)\[\]/\\#]"""), " ")

        // Remove common volume keywords (word boundary or space-delimited to avoid matching parts of words)
        val keywords =
            listOf("volume", "vol", "tome", "chapter", "ch", "issue", "book", "part", "v")
        var temp = cleaned.lowercase()
        for (kw in keywords) {
            temp = temp.replace(Regex("\\b$kw\\b"), "")
            if (kw == "v") {
                temp = temp.replace(Regex("\\bv(?=\\d)"), "")
            }
        }

        val remainingNoWhitespace = temp.replace(Regex("\\s+"), "")
        return remainingNoWhitespace.isEmpty() ||
            remainingNoWhitespace.matches(Regex("""\d+(?:\.\d+)?"""))
    }

    fun formatIssueNumber(issueNum: Float): String {
        val intPart = issueNum.toInt()
        val fracPart = issueNum - intPart
        val intStr =
            if (intPart >= 0) {
                intPart.toString().padStart(2, '0')
            } else {
                "-" + (-intPart).toString().padStart(2, '0')
            }
        if (fracPart == 0f) {
            return intStr
        }
        val s = issueNum.toString()
        val cleanS =
            if (s.contains('.')) {
                var temp = s
                while (temp.endsWith('0')) {
                    temp = temp.dropLast(1)
                }
                if (temp.endsWith('.')) temp.dropLast(1) else temp
            } else {
                s
            }

        val dotIndex = cleanS.indexOf('.')
        if (dotIndex == -1) {
            val parsedIntPart = cleanS.toInt()
            return if (parsedIntPart >= 0) {
                parsedIntPart.toString().padStart(2, '0')
            } else {
                "-" + (-parsedIntPart).toString().padStart(2, '0')
            }
        }
        val parsedIntPart = cleanS.substring(0, dotIndex).toInt()
        val parsedFracPart = cleanS.substring(dotIndex)
        val parsedIntStr =
            if (parsedIntPart >= 0) {
                parsedIntPart.toString().padStart(2, '0')
            } else {
                "-" + (-parsedIntPart).toString().padStart(2, '0')
            }
        return parsedIntStr + parsedFracPart
    }
}
