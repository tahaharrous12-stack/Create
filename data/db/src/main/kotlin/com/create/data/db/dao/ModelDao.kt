package com.create.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.create.data.db.entity.ModelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ModelDao {

    /** Siembra sin sobrescribir (para el preset inicial). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIfAbsent(models: List<ModelEntity>): List<Long>

    /** Sincronización completa desde el proveedor (sobrescribe). */
    @Upsert
    suspend fun upsertAll(models: List<ModelEntity>)

    @Query("SELECT * FROM models WHERE providerId = :providerId ORDER BY rank ASC, modelId ASC")
    suspend fun byProvider(providerId: String): List<ModelEntity>

    @Query("SELECT * FROM models WHERE providerId = :providerId ORDER BY rank ASC, modelId ASC")
    fun observeByProvider(providerId: String): Flow<List<ModelEntity>>

    @Query("SELECT * FROM models WHERE providerId = :providerId AND modelId = :modelId LIMIT 1")
    suspend fun find(providerId: String, modelId: String): ModelEntity?

    @Query("UPDATE models SET rank = :rank, rankEdited = 1 WHERE providerId = :providerId AND modelId = :modelId")
    suspend fun updateRank(providerId: String, modelId: String, rank: Int)

    @Query("UPDATE models SET enabled = :enabled WHERE providerId = :providerId AND modelId = :modelId")
    suspend fun setEnabled(providerId: String, modelId: String, enabled: Boolean)

    @Query("DELETE FROM models WHERE rowId = :rowId")
    suspend fun deleteById(rowId: Long)

    @Query("DELETE FROM models WHERE providerId = :providerId")
    suspend fun deleteByProvider(providerId: String)

    @Query("SELECT COUNT(*) FROM models WHERE providerId = :providerId")
    suspend fun countByProvider(providerId: String): Int
}
