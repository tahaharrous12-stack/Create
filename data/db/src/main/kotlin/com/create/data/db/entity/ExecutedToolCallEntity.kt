package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Tabla executed_tool_calls: un tool_call nunca se ejecuta dos veces.
 * El agente calcula un hash determinista de la llamada (chatId + herramienta +
 * argumentos canónicos) y consulta/wasExecuted antes de ejecutar (bloque E).
 */
@Entity(
    tableName = "executed_tool_calls",
    indices = [Index(value = ["chatId", "callHash"], unique = true)],
)
data class ExecutedToolCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chatId: String,
    val callHash: String,
    val toolName: String,
    val executedAt: Long,
)
