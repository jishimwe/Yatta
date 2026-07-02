package com.jpishimwe.yatta.di

import com.jpishimwe.yatta.data.metadata.MetadataProvider
import com.jpishimwe.yatta.data.metadata.remote.MangaDexApi
import com.jpishimwe.yatta.data.metadata.remote.MangaDexProvider
import com.jpishimwe.yatta.data.metadata.remote.MangaDexRateLimitInterceptor
import com.jpishimwe.yatta.data.metadata.remote.MangaDexUserAgentInterceptor
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.Multibinds
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import javax.inject.Singleton

private const val MANGADEX_BASE_URL = "https://api.mangadex.org/"

/**
 * MangaDex client wiring: OkHttp (User-Agent + 429 backoff, plus an optional debug-only logging
 * interceptor contributed via [Multibinds] — see `src/debug/.../NetworkLoggingModule.kt`), a
 * kotlinx.serialization `Json`, Retrofit, and the [MangaDexApi] it creates.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {
    @Binds
    @Singleton
    abstract fun bindMetadataProvider(impl: MangaDexProvider): MetadataProvider

    /** Empty by default (release); the debug source set contributes an `@IntoSet` logging interceptor. */
    @Multibinds
    abstract fun loggingInterceptors(): Set<Interceptor>

    companion object {
        @Provides
        @Singleton
        fun provideJson(): Json = Json { ignoreUnknownKeys = true }

        @Provides
        @Singleton
        fun provideOkHttpClient(
            loggingInterceptors: Set<@JvmSuppressWildcards Interceptor>,
        ): OkHttpClient =
            OkHttpClient
                .Builder()
                .addInterceptor(MangaDexUserAgentInterceptor())
                .addInterceptor(MangaDexRateLimitInterceptor())
                .apply { loggingInterceptors.forEach { addInterceptor(it) } }
                .build()

        @Provides
        @Singleton
        fun provideRetrofit(
            okHttpClient: OkHttpClient,
            json: Json,
        ): Retrofit =
            Retrofit
                .Builder()
                .baseUrl(MANGADEX_BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
                .build()

        @Provides
        @Singleton
        fun provideMangaDexApi(retrofit: Retrofit): MangaDexApi =
            retrofit.create(MangaDexApi::class.java)
    }
}
