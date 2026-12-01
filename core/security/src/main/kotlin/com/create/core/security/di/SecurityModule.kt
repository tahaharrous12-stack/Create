package com.create.core.security.di

import com.create.core.security.AndroidKeystoreKeyWrapper
import com.create.core.security.KeyWrapper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {

    @Provides
    @Singleton
    fun provideKeyWrapper(): KeyWrapper = AndroidKeystoreKeyWrapper()
}
