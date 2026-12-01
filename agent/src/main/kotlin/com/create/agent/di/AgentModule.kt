package com.create.agent.di

import com.create.agent.auto.AutoCodeEngine
import com.create.agent.gateway.DefaultAgentGateway
import com.create.agent.net.DefaultLlmPortResolver
import com.create.agent.sync.CatalogSyncer
import com.create.core.ai.AutoCodeRunner
import com.create.core.ai.CatalogSynchronizer
import com.create.core.ai.LlmPortResolver
import com.create.core.ai.ModelListResolver
import com.create.core.chat.AgentGateway
import com.create.core.chat.ChatRunner
import com.create.agent.engine.DefaultChatRunner
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import dagger.Binds
import dagger.Module
import dagger.Provides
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

    @Provides
    @Singleton
    fun provideSandboxPolicy(): SandboxPolicy = SandboxPolicy()

    @Provides
    @Singleton
    fun provideShellRunner(policy: SandboxPolicy): ShellRunner = ShellRunner(policy)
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

    @Binds
    @Singleton
    abstract fun bindChatRunner(impl: DefaultChatRunner): ChatRunner

    @Binds
    @Singleton
    abstract fun bindAutoCodeRunner(impl: AutoCodeEngine): AutoCodeRunner

    @Binds
    @Singleton
    abstract fun bindAgentGateway(impl: DefaultAgentGateway): AgentGateway
}
