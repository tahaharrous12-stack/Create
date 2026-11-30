package com.create.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import com.create.data.db.dao.ChatDao
import com.create.data.db.dao.ProjectDao
import com.create.data.db.dao.ToolCallDao
import com.create.data.db.dao.UsageDao
import com.create.data.db.entity.ChatEntity
import com.create.data.db.entity.ExecutedToolCallEntity
import com.create.data.db.entity.ProjectEntity
import com.create.data.db.entity.UsageLedgerEntity

/**
 * Esquema v1 (bloque A). Los bloques siguientes añaden entidades con
 * @AutoMigration (proveedores/claves/modelos en B, apps/builds/jobs en F–H).
 */
@Database(
    entities = [
        ProjectEntity::class,
        ChatEntity::class,
        UsageLedgerEntity::class,
        ExecutedToolCallEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class CreateDatabase : RoomDatabase() {

    abstract fun projectDao(): ProjectDao

    abstract fun chatDao(): ChatDao

    abstract fun usageDao(): UsageDao

    abstract fun toolCallDao(): ToolCallDao

    companion object {
        const val NAME = "create.db"
    }
}
