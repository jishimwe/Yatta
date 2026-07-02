package com.jpishimwe.yatta.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import okhttp3.Interceptor
import okhttp3.logging.HttpLoggingInterceptor

/** Debug-only: contributes a BASIC-level logging interceptor into [NetworkModule]'s `Set<Interceptor>`. */
@Module
@InstallIn(SingletonComponent::class)
object NetworkLoggingModule {
    @Provides
    @IntoSet
    fun provideLoggingInterceptor(): Interceptor =
        HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC }
}
