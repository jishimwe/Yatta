package com.jpishimwe.yatta.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        LibraryEntity::class,
        SeriesEntity::class,
        ComicEntity::class,
        ReadProgressEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class YattaDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    abstract fun seriesDao(): SeriesDao

    abstract fun comicDao(): ComicDao

    abstract fun readProgressDao(): ReadProgressDao
}
