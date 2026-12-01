package com.create.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.create.core.model.KeyStatus
import com.create.data.db.entity.ApiKeyEntity

@Dao
interface ApiKeyDao {

    /** Devuelve rowId o -1 si ya existe la misma clave en el proveedor. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(key: ApiKeyEntity): Long

    @Query("SELECT * FROM api_keys WHERE providerId = :providerId ORDER BY createdAt ASC")
    suspend fun byProvider(providerId: String): List<ApiKeyEntity>

    @Query("SELECT * FROM api_keys WHERE id = :id")
    suspend fun getById(id: String): ApiKeyEntity?

    @Query("UPDATE api_keys SET status = :status, lastErrorCategory = :lastErrorCategory, lastErrorAt = :lastErrorAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: KeyStatus, lastErrorCategory: String?, lastErrorAt: Long?)

    @Query("DELETE FROM api_keys WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM api_keys WHERE providerId = :providerId")
    suspend fun countByProvider(providerId: String): Int
}
