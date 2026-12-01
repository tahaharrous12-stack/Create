package com.create.data.files.di

import android.content.Context
import com.create.core.chat.ProjectFileRepository
import com.create.core.chat.ProjectRepository
import com.create.core.common.time.CreateClock
import com.create.data.files.mirror.ProjectMirror
import com.create.data.files.repo.ProjectFileRepositoryImpl
import com.create.data.files.repo.ProjectRepositoryImpl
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
abstract class FilesBindsModule {

    @Binds
    abstract fun bindProjectRepository(impl: ProjectRepositoryImpl): ProjectRepository

    @Binds
    abstract fun bindProjectFileRepository(impl: ProjectFileRepositoryImpl): ProjectFileRepository
}

@Module
@InstallIn(SingletonComponent::class)
object FilesProvidesModule {

    @Provides
    @Singleton
    fun provideProjectsRoot(@ApplicationContext context: Context): File = File(context.filesDir, "projects")

    @Provides
    @Singleton
    fun provideProjectMirror(projectsRoot: File, clock: CreateClock): ProjectMirror = ProjectMirror(projectsRoot, clock)
}
