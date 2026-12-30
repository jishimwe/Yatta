package com.jpishimwe.yatta.di

import com.jpishimwe.yatta.data.scan.ContentResolverSafDocumentSource
import com.jpishimwe.yatta.data.scan.SafDocumentSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ScanModule {
    @Binds
    @Singleton
    abstract fun bindSafDocumentSource(impl: ContentResolverSafDocumentSource): SafDocumentSource
}
