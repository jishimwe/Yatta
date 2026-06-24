package com.jpishimwe.yatta.model

data class ScanState(
    val running: Boolean,
    val done: Int = 0,
    val total: Int = 0,
    val error: String? = null,
)
