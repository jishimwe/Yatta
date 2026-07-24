package com.jpishimwe.yatta.model

import kotlinx.serialization.Serializable

@Serializable
enum class NumberKind {
    Volume,
    Issue,
    Chapter,
    Tome,
    Book,
    Part,
    Unknown,
}

@Serializable
data class ParsedComicName(
    val series: String,
    val number: Float? = null,
    val numberKind: NumberKind = NumberKind.Unknown,
    val year: Int? = null,
    val edition: String? = null,
)
