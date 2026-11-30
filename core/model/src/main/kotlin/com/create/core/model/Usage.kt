package com.create.core.model

/** Entrada del ledger de uso (presupuesto diario: aviso al 80%, corte al 100%). */
data class UsageEntry(
    val id: Long = 0,
    val ts: Long,
    val providerId: String? = null,
    val modelId: String? = null,
    val chatId: String? = null,
    val kind: String = "LLM",
    val inputTokens: Long = 0,
    val outputTokens: Long = 0,
    val costUsd: Double = 0.0,
)
