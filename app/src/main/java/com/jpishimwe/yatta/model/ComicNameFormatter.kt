package com.jpishimwe.yatta.model

object ComicNameFormatter {
    fun canonical(
        parsed: ParsedComicName,
        medium: Medium = Medium.Comic,
    ): String {
        val series = parsed.series
        val num = parsed.number
        if (num == null) return series

        val formattedNum = formatNumber(num, minDigits(parsed.numberKind, medium))
        val yearSuffix =
            if (parsed.year != null && (medium == Medium.Comic || medium == Medium.Unknown)) {
                " (${parsed.year})"
            } else {
                ""
            }

        val effectiveMedium = if (medium == Medium.Unknown) Medium.Comic else medium

        return when (effectiveMedium) {
            Medium.Manga -> {
                when (parsed.numberKind) {
                    NumberKind.Chapter -> "$series Ch. $formattedNum"
                    else -> "$series Vol. $formattedNum"
                }
            }
            Medium.BD -> {
                "$series Tome $formattedNum"
            }
            Medium.Comic -> {
                when (parsed.numberKind) {
                    NumberKind.Issue -> "$series #$formattedNum$yearSuffix"
                    NumberKind.Chapter -> "$series Ch. $formattedNum$yearSuffix"
                    NumberKind.Tome -> "$series Tome $formattedNum$yearSuffix"
                    else -> "$series Vol. $formattedNum$yearSuffix"
                }
            }
            Medium.Unknown -> "$series Vol. $formattedNum$yearSuffix"
        }
    }

    private fun minDigits(
        kind: NumberKind,
        medium: Medium,
    ): Int =
        when (medium) {
            Medium.Manga, Medium.BD -> if (kind == NumberKind.Chapter) 3 else 2
            Medium.Comic -> if (kind == NumberKind.Issue || kind == NumberKind.Chapter) 3 else 2
            Medium.Unknown -> 2
        }

    fun formatNumber(
        number: Float,
        minDigits: Int,
    ): String {
        val intPart = number.toInt()
        val fracPart = number - intPart

        if (fracPart == 0f) {
            return if (intPart >= 0) {
                intPart.toString().padStart(minDigits, '0')
            } else {
                "-" + (-intPart).toString().padStart(minDigits, '0')
            }
        }

        val s = number.toString()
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
        if (dotIndex == -1) return cleanS.toInt().toString().padStart(minDigits, '0')
        val parsedInt = cleanS.substring(0, dotIndex).toInt()
        val parsedFrac = cleanS.substring(dotIndex)
        val formattedInt =
            if (parsedInt >= 0) {
                parsedInt.toString().padStart(minDigits, '0')
            } else {
                "-" + (-parsedInt).toString().padStart(minDigits, '0')
            }
        return formattedInt + parsedFrac
    }
}
