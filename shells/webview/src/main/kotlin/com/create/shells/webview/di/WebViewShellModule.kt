package com.create.shells.webview.di

import com.create.shells.webview.ApkTemplateInjector
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object WebViewShellModule {

    @Provides
    @Singleton
    fun provideApkTemplateInjector(apkBuilder: com.create.core.apkbuild.ApkBuilder): ApkTemplateInjector =
        ApkTemplateInjector(apkBuilder)
}