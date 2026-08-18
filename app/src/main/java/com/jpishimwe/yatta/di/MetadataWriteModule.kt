package com.jpishimwe.yatta.di

import com.jpishimwe.yatta.data.metadata.write.CbzMetadataWriter
import com.jpishimwe.yatta.data.metadata.write.GatingMetadataWriter
import com.jpishimwe.yatta.data.metadata.write.MetadataWriter
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

/** Marks the un-gated [MetadataWriter] — the archive-format implementation that
 * [GatingMetadataWriter] delegates to once write consent (#35) has been checked. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ArchiveMetadataWriter

@Module
@InstallIn(SingletonComponent::class)
abstract class MetadataWriteModule {
    @Binds
    @ArchiveMetadataWriter
    @Singleton
    abstract fun bindArchiveMetadataWriter(impl: CbzMetadataWriter): MetadataWriter

    /** The gated [MetadataWriter] both write call sites actually depend on — see
     * [GatingMetadataWriter]'s KDoc for why this is the single choke point. */
    @Binds
    @Singleton
    abstract fun bindMetadataWriter(impl: GatingMetadataWriter): MetadataWriter
}
