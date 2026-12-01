package com.create.agent.di

import com.create.agent.net.DefaultLlmPortResolver
import com.create.agent.sync.CatalogSyncer
import com.create.core.ai.CatalogSynchronizer
import com.create.core.ai.LlmPortResolver
import com.create.core.ai.ModelListResolver
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object AgentProvidesModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class AgentBindsModule {

    @Binds
    @Singleton
    abstract fun bindLlmPortResolver(impl: DefaultLlmPortResolver): LlmPortResolver

    @Binds
    @Singleton
    abstract fun bindModelListResolver(impl: DefaultLlmPortResolver): ModelListResolver

    @Binds
    @Singleton
    abstract fun bindCatalogSynchronizer(impl: CatalogSyncer): CatalogSynchronizer
}
