package com.jpishimwe.yatta.data.scan

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts a series name and optional issue/volume number from a comic filename.
 * Thin adapter delegating to [ComicNameParser].
 */
@Singleton
class FilenameParser
    @Inject
    constructor(
        private val comicNameParser: ComicNameParser,
    ) {
        fun parse(filename: String): Pair<String, Float?> {
            val parsed = comicNameParser.parse(filename)
            return parsed.series to parsed.number
        }
    }
