package com.create.data.db.di

import android.content.Context
import androidx.room.Room
import com.create.data.db.CreateDatabase
import com.create.data.db.CreateMigrations
import com.create.data.db.dao.ChatDao
import com.create.data.db.dao.ProjectDao
import com.create.data.db.dao.ToolCallDao
import com.create.data.db.dao.UsageDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): CreateDatabase =
        Room.databaseBuilder(context, CreateDatabase::class.java, CreateDatabase.NAME)
            .addMigrations(*CreateMigrations.ALL)
            .build()

    @Provides
    fun provideProjectDao(database: CreateDatabase): ProjectDao = database.projectDao()

    @Provides
    fun provideChatDao(database: CreateDatabase): ChatDao = database.chatDao()

    @Provides
    fun provideUsageDao(database: CreateDatabase): UsageDao = database.usageDao()

    @Provides
    fun provideToolCallDao(database: CreateDatabase): ToolCallDao = database.toolCallDao()
}
