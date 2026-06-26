package com.jpishimwe.yatta.di

import android.app.ActivityManager
import android.content.Context
import com.jpishimwe.yatta.data.ComicSettingsStore
import com.jpishimwe.yatta.data.RoomComicSettingsStore
import com.jpishimwe.yatta.reader.decode.FileSubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.MemoryBudget
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.PageThumbnailStore
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.computeMemoryBudget
import com.jpishimwe.yatta.reader.decode.downscaleToJpeg
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.inject.Singleton

private const val PAGE_THUMB_BUDGET_BYTES = 32L * 1024 * 1024

/** Reader-engine dependencies: dispatchers, memory budget, page cache, source factory, and settings store. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ReaderModule {
    @Binds
    @Singleton
    abstract fun bindComicSettingsStore(impl: RoomComicSettingsStore): ComicSettingsStore

    companion object {
        @Provides
        @IoDispatcher
        fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @DefaultDispatcher
        fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

        @Provides
        @Singleton
        fun provideSubSamplingSourceFactory(): SubSamplingSourceFactory =
            FileSubSamplingSourceFactory()

        @Provides
        @Singleton
        fun provideMemoryBudget(
            @ApplicationContext context: Context,
        ): MemoryBudget {
            val metrics = context.resources.displayMetrics
            val heapClassMb =
                (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).memoryClass
            return computeMemoryBudget(metrics.widthPixels, metrics.heightPixels, heapClassMb)
        }

        @Provides
        @Singleton
        fun providePageExtractionCache(
            @ApplicationContext context: Context,
            budget: MemoryBudget,
        ): PageExtractionCache {
            val dir = File(context.cacheDir, "pages")
            return PageExtractionCache(root = dir, maxBytes = budget.maxDiskCacheBytes)
        }

        @Provides
        @Singleton
        fun providePageThumbnailStore(
            @ApplicationContext context: Context,
        ): PageThumbnailStore {
            val dir = File(context.cacheDir, "page-thumbs")
            return PageThumbnailStore(
                root = dir,
                maxBytes = PAGE_THUMB_BUDGET_BYTES,
                downscale = { src, dest -> downscaleToJpeg(src, dest) },
            )
        }
    }
}
