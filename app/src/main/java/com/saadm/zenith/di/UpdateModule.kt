package com.saadm.zenith.di

import com.saadm.zenith.data.update.AppUpdater
import com.saadm.zenith.data.update.HttpUpdateSource
import com.saadm.zenith.data.update.UpdateSource
import com.saadm.zenith.domain.update.Updater
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class UpdateModule {
    @Binds
    abstract fun bindUpdateSource(impl: HttpUpdateSource): UpdateSource

    @Binds
    abstract fun bindUpdater(impl: AppUpdater): Updater
}
