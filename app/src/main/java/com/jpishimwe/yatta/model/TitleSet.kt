package com.jpishimwe.yatta.model

import kotlinx.serialization.Serializable

@Serializable
data class LocalizedTitle(
    val lang: String,
    val value: String,
)

@Serializable
data class TitleSet(
    val canonical: String,
    val all: List<LocalizedTitle> = emptyList(),
) {
    val english: String?
        get() =
            findLanguage("en")
                ?: findLanguage("en-us")
                ?: findLanguage("en-gb")

    val romaji: String?
        get() =
            findLanguage("ja-ro")
                ?: findLanguage("ja-latn")
                ?: findLanguage("zh-ro")
                ?: findLanguage("ko-ro")

    val native: String?
        get() =
            findLanguage("ja")
                ?: findLanguage("zh")
                ?: findLanguage("ko")

    private fun findLanguage(code: String): String? =
        all
            .firstOrNull {
                it.lang.equals(code, ignoreCase = true)
            }?.value

    fun preferred(
        language: TitleLanguage,
        originalLanguage: String? = null,
    ): String =
        when (language) {
            TitleLanguage.English -> english ?: romaji ?: native ?: canonical
            TitleLanguage.Romaji -> romaji ?: native ?: english ?: canonical
            TitleLanguage.Native -> native ?: romaji ?: english ?: canonical
        }
}
