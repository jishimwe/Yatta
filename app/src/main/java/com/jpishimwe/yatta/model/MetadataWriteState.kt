package com.jpishimwe.yatta.model

/** Progress of a [com.jpishimwe.yatta.data.scan.MetadataWriteWorker] batch write-back run. */
data class MetadataWriteState(
    val running: Boolean,
    val done: Int = 0,
    val total: Int = 0,
    val failed: Int = 0,
    val error: String? = null,
)
