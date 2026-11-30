package com.create.core.model

enum class Modality {
    TEXT,
    IMAGE,
    VIDEO,
}

enum class Capability {
    STREAMING,
    TOOL_CALLING,
    JSON_MODE,
    VISION,
    REASONING,
}

data class ModelInfo(
    val id: String,
    val providerId: String,
    val displayName: String,
    val modality: Modality = Modality.TEXT,
    val capabilities: Set<Capability> = emptySet(),
    val contextTokens: Long = 0,
    val inputPricePer1M: Double? = null,
    val outputPricePer1M: Double? = null,
    val rank: Int = 0,
    val enabled: Boolean = true,
)
