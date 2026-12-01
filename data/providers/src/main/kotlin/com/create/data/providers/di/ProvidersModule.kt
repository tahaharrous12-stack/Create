package com.create.data.providers.di

import android.content.Context
import com.create.core.ai.CircuitBreaker
import com.create.core.ai.HealthRepository
import com.create.core.ai.ModelCatalogRepository
import com.create.core.ai.ProviderKeyRepository
import com.create.core.ai.UsageRepository
import com.create.core.common.time.CreateClock
import com.create.core.common.time.SystemCreateClock
import com.create.core.security.KeyVault
import com.create.core.security.KeyWrapper
import com.create.data.providers.repo.HealthRepositoryImpl
import com.create.data.providers.repo.ModelCatalogRepositoryImpl
import com.create.data.providers.repo.ProviderRepositoryImpl
import com.create.data.providers.repo.UsageRepositoryImpl
import com.create.data.providers.store.BudgetStore
import com.create.data.providers.store.DataStoreBudgetStore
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
abstract class RepositoriesBindsModule {

    @Binds
    abstract fun bindProviderKeyRepository(impl: ProviderRepositoryImpl): ProviderKeyRepository

    @Binds
    abstract fun bindModelCatalogRepository(impl: ModelCatalogRepositoryImpl): ModelCatalogRepository

    @Binds
    abstract fun bindUsageRepository(impl: UsageRepositoryImpl): UsageRepository

    @Binds
    abstract fun bindHealthRepository(impl: HealthRepositoryImpl): HealthRepository

    @Binds
    abstract fun bindBudgetStore(impl: DataStoreBudgetStore): BudgetStore
}

@Module
@InstallIn(SingletonComponent::class)
object ProvidersProvidesModule {

    @Provides
    @Singleton
    fun provideKeyVault(wrapper: KeyWrapper, @ApplicationContext context: Context): KeyVault =
        KeyVault(wrapper, File(context.filesDir, "keys"))

    @Provides
    @Singleton
    fun provideCircuitBreaker(clock: CreateClock): CircuitBreaker = CircuitBreaker(clock)

    @Provides
    fun provideCreateClock(): CreateClock = SystemCreateClock()
}
