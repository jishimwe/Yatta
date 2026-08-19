package com.jpishimwe.yatta.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.jpishimwe.yatta.data.local.ComicDao
import com.jpishimwe.yatta.data.local.LibraryDao
import com.jpishimwe.yatta.data.local.MIGRATION_1_2
import com.jpishimwe.yatta.data.local.MIGRATION_2_3
import com.jpishimwe.yatta.data.local.MIGRATION_3_4
import com.jpishimwe.yatta.data.local.MIGRATION_4_5
import com.jpishimwe.yatta.data.local.MIGRATION_5_6
import com.jpishimwe.yatta.data.local.MIGRATION_6_7
import com.jpishimwe.yatta.data.local.ReadProgressDao
import com.jpishimwe.yatta.data.local.SeriesDao
import com.jpishimwe.yatta.data.local.YattaDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Qualifier
import javax.inject.Singleton

/** Marks the directory where cover thumbnails are written (internal storage, /files/thumbs). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ThumbnailsDir

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): YattaDatabase =
        Room
            .databaseBuilder(context, YattaDatabase::class.java, "yatta.db")
            .addMigrations(
                MIGRATION_1_2,
                MIGRATION_2_3,
                MIGRATION_3_4,
                MIGRATION_4_5,
                MIGRATION_5_6,
                MIGRATION_6_7,
            ).build()

    @Provides
    fun provideLibraryDao(db: YattaDatabase): LibraryDao = db.libraryDao()

    @Provides
    fun provideSeriesDao(db: YattaDatabase): SeriesDao = db.seriesDao()

    @Provides
    fun provideComicDao(db: YattaDatabase): ComicDao = db.comicDao()

    @Provides
    fun provideReadProgressDao(db: YattaDatabase): ReadProgressDao = db.readProgressDao()

    @Provides
    @Singleton
    fun provideWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)

    @Provides
    @Singleton
    @ThumbnailsDir
    fun provideThumbnailsDir(
        @ApplicationContext context: Context,
    ): File {
        val oldDir = File(context.filesDir, "thumbs")
        if (oldDir.exists()) {
            oldDir.deleteRecursively()
        }
        return File(context.filesDir, "thumbs2").also { it.mkdirs() }
    }
}
