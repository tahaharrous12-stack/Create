package com.create.core.apkbuild.di

import com.create.core.apkbuild.ApkBuilder
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.security.SecureRandom
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ApkBuildModule {

    @Provides
    @Singleton
    fun provideSecureRandom(): SecureRandom = SecureRandom()

    @Provides
    @Singleton
    fun provideApkBuilder(secureRandom: SecureRandom): ApkBuilder = ApkBuilder(secureRandom)
}