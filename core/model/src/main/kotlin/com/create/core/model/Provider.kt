package com.create.core.model

enum class ProviderType {
    OPENAI_COMPATIBLE,
    ANTHROPIC,
    GEMINI,
    CUSTOM,
}

data class Provider(
    val id: String,
    val type: ProviderType,
    val name: String,
    val baseUrl: String? = null,
    val enabled: Boolean = true,
    val rank: Int = 0,
)
