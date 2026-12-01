package com.create.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.create.data.db.entity.ProviderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ProviderDao {

    @Upsert
    suspend fun upsert(provider: ProviderEntity)

    @Query("SELECT * FROM providers ORDER BY rank ASC, id ASC")
    fun observeAll(): Flow<List<ProviderEntity>>

    @Query("SELECT * FROM providers WHERE id = :id")
    suspend fun getById(id: String): ProviderEntity?

    @Query("DELETE FROM providers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM providers")
    suspend fun count(): Int
}
