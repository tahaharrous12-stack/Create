package com.create.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.create.data.db.entity.ExecutedToolCallEntity

@Dao
interface ToolCallDao {

    /**
     * Registra una ejecución de tool call. Devuelve el rowId si se insertó, o
     * -1 si ya existía (conflicto del índice único chatId+callHash): en ese caso
     * la llamada YA se ejecutó antes y NO debe repetirse.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(call: ExecutedToolCallEntity): Long

    @Query("SELECT EXISTS(SELECT 1 FROM executed_tool_calls WHERE chatId = :chatId AND callHash = :callHash)")
    suspend fun wasExecuted(chatId: String, callHash: String): Boolean

    @Query("SELECT * FROM executed_tool_calls WHERE chatId = :chatId ORDER BY executedAt ASC")
    suspend fun byChat(chatId: String): List<ExecutedToolCallEntity>

    @Query("DELETE FROM executed_tool_calls WHERE chatId = :chatId")
    suspend fun deleteByChat(chatId: String)
}
