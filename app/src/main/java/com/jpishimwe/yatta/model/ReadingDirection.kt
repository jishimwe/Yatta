package com.jpishimwe.yatta.model

import kotlinx.serialization.Serializable

/** Page-advance direction. RTL reverses both page order and swipe direction (manga). */
@Serializable
enum class ReadingDirection {
    Ltr,
    Rtl,
}
