package com.create.data.chats.di

import android.content.Context
import com.create.core.ai.PromptRepository
import com.create.core.chat.ArtifactRepository
import com.create.core.chat.ChatRepository
import com.create.core.chat.TranscriptRepository
import com.create.data.chats.JsonlArtifactRepository
import com.create.data.chats.JsonlPromptRepository
import com.create.data.chats.JsonlTranscriptRepository
import com.create.data.chats.RoomChatRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class ChatsBindsModule {

    @Binds
    abstract fun bindChatRepository(impl: RoomChatRepository): ChatRepository

    @Binds
    abstract fun bindTranscriptRepository(impl: JsonlTranscriptRepository): TranscriptRepository

    @Binds
    abstract fun bindArtifactRepository(impl: JsonlArtifactRepository): ArtifactRepository

    @Binds
    abstract fun bindPromptRepository(impl: JsonlPromptRepository): PromptRepository
}

@Module
@InstallIn(SingletonComponent::class)
object ChatsProvidesModule {

    @Provides
    @Singleton
    fun provideChatsDir(@ApplicationContext context: Context): File = File(context.filesDir, "chats")

    @Provides
    @Singleton
    fun provideArtifactsDir(@ApplicationContext context: Context): File = File(context.filesDir, "artifacts")
}
