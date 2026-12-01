package com.create.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.create.data.db.dao.ApiKeyDao
import com.create.data.db.dao.ChatDao
import com.create.data.db.dao.ModelDao
import com.create.data.db.dao.ProjectDao
import com.create.data.db.dao.ProviderDao
import com.create.data.db.dao.ToolCallDao
import com.create.data.db.dao.UsageDao
import com.create.data.db.entity.ApiKeyEntity
import com.create.data.db.entity.ChatEntity
import com.create.data.db.entity.ExecutedToolCallEntity
import com.create.data.db.entity.ModelEntity
import com.create.data.db.entity.ProjectEntity
import com.create.data.db.entity.ProviderEntity
import com.create.data.db.entity.UsageLedgerEntity

/**
 * v2 (bloque B): añade providers, api_keys (cifradas) y models.
 * Las migraciones se registran en [CreateMigrations].
 */
@Database(
    entities = [
        ProjectEntity::class,
        ChatEntity::class,
        UsageLedgerEntity::class,
        ExecutedToolCallEntity::class,
        ProviderEntity::class,
        ApiKeyEntity::class,
        ModelEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class CreateDatabase : RoomDatabase() {

    abstract fun projectDao(): ProjectDao

    abstract fun chatDao(): ChatDao

    abstract fun usageDao(): UsageDao

    abstract fun toolCallDao(): ToolCallDao

    abstract fun providerDao(): ProviderDao

    abstract fun apiKeyDao(): ApiKeyDao

    abstract fun modelDao(): ModelDao

    companion object {
        const val NAME = "create.db"
    }
}
