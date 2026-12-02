package com.create.agent.di

import com.create.agent.auto.AutoCodeEngine
import com.create.agent.gateway.DefaultAgentGateway
import com.create.agent.media.DefaultImageGenerationService
import com.create.agent.media.DefaultVideoJobService
import com.create.agent.media.MediaImagePortResolver
import com.create.agent.media.MediaVideoPortResolver
import com.create.core.ai.ImageGenerationService
import com.create.core.ai.ImagePortResolver
import com.create.core.ai.VideoJobService
import com.create.core.ai.VideoPortResolver
import com.create.agent.net.DefaultLlmPortResolver
import com.create.agent.sync.CatalogSyncer
import com.create.agent.toolchains.OkHttpToolchainDownloader
import com.create.agent.toolchains.PackageManager
import com.create.agent.toolchains.BuildManager
import com.create.agent.toolchains.ToolchainDownloader
import com.create.agent.toolchains.ToolchainsRepositoryImpl
import com.create.core.chat.AutoCodeRunner
import com.create.core.ai.CatalogSynchronizer
import com.create.core.ai.LlmPortResolver
import com.create.core.ai.ModelListResolver
import com.create.core.chat.AgentGateway
import com.create.core.chat.ChatRunner
import com.create.core.chat.ToolchainsRepository
import com.create.agent.engine.DefaultChatRunner
import com.create.sandbox.SandboxPolicy
import com.create.sandbox.ShellRunner
import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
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

    @Provides
    @Singleton
    fun provideToolchainsRoot(@ApplicationContext context: Context): File =
        File(context.filesDir, "toolchains")

    @Provides
    @Singleton
    fun provideFilesRoot(@ApplicationContext context: Context): File = context.filesDir

    @Provides
    @Singleton
    fun provideToolchainDownloader(client: OkHttpClient): ToolchainDownloader =
        OkHttpToolchainDownloader(client)

    @Provides
    @Singleton
    fun providePackageManager(
        toolchainsRoot: File,
        downloader: ToolchainDownloader,
        shellRunner: ShellRunner,
        clock: com.create.core.common.time.CreateClock,
    ): PackageManager = PackageManager(toolchainsRoot, downloader, shellRunner, clock)

    @Provides
    @Singleton
    fun provideBuildManager(
        filesRoot: File,
        packageManager: PackageManager,
        shellRunner: ShellRunner,
        keyVault: com.create.core.security.KeyVault,
    ): BuildManager = BuildManager(filesRoot, packageManager, shellRunner, keyVault)

    @Provides
    @Singleton
    fun provideAppUpdateManager(
        downloader: ToolchainDownloader,
        client: OkHttpClient,
        @ApplicationContext context: Context,
    ): com.create.agent.updates.AppUpdateManager {
        val versionCode = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        }.getOrDefault(1)
        return com.create.agent.updates.AppUpdateManager(
            downloader = downloader,
            client = client,
            updatesRoot = File(context.filesDir, "updates"),
            currentVersionCode = versionCode,
        )
    }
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

    @Binds
    @Singleton
    abstract fun bindToolchainsRepository(impl: ToolchainsRepositoryImpl): ToolchainsRepository

    @Binds
    @Singleton
    abstract fun bindImagePortResolver(impl: MediaImagePortResolver): ImagePortResolver

    @Binds
    @Singleton
    abstract fun bindVideoPortResolver(impl: MediaVideoPortResolver): VideoPortResolver

    @Binds
    @Singleton
    abstract fun bindImageGenerationService(impl: DefaultImageGenerationService): ImageGenerationService

    @Binds
    @Singleton
    abstract fun bindVideoJobService(impl: DefaultVideoJobService): VideoJobService

    @Binds
    @Singleton
    abstract fun bindAppUpdatesRepository(impl: com.create.agent.updates.AppUpdateManager): com.create.core.ai.AppUpdatesRepository
}
