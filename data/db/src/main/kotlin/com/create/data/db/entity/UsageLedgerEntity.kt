package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Ledger de uso: alimenta "Uso y coste" y el presupuesto diario
 * (aviso al 80% y corte al 100%, bloque B).
 */
@Entity(
    tableName = "usage_ledger",
    indices = [Index("ts"), Index("chatId")],
)
data class UsageLedgerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ts: Long,
    val providerId: String? = null,
    val modelId: String? = null,
    val chatId: String? = null,
    val kind: String = "LLM",
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val costUsd: Double = 0.0,
    val metaJson: String? = null,
)
