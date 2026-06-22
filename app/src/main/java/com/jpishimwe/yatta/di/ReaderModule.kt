package com.jpishimwe.yatta.di

import android.app.ActivityManager
import android.content.Context
import com.jpishimwe.yatta.reader.decode.FileSubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.PageExtractionCache
import com.jpishimwe.yatta.reader.decode.SubSamplingSourceFactory
import com.jpishimwe.yatta.reader.decode.computeMemoryBudget
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.io.File
import javax.inject.Singleton

/** Reader-engine dependencies: dispatchers, the disk page-cache, and the telephoto source factory. */
@Module
@InstallIn(SingletonComponent::class)
object ReaderModule {
    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @Singleton
    fun provideSubSamplingSourceFactory(): SubSamplingSourceFactory = FileSubSamplingSourceFactory()

    @Provides
    @Singleton
    fun providePageExtractionCache(
        @ApplicationContext context: Context,
    ): PageExtractionCache {
        val metrics = context.resources.displayMetrics
        val heapClassMb =
            (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).memoryClass
        val budget = computeMemoryBudget(metrics.widthPixels, metrics.heightPixels, heapClassMb)
        val dir = File(context.cacheDir, "pages")
        return PageExtractionCache(root = dir, maxBytes = budget.maxDiskCacheBytes)
    }
}
