package com.create.agent.net

import com.create.core.ai.LlmPort
import com.create.core.ai.LlmPortResolver
import com.create.core.ai.ModelListPort
import com.create.core.ai.ModelListResolver
import com.create.core.common.result.CreateError
import com.create.core.model.Provider
import com.create.core.model.ProviderType
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Resuelve adaptadores por tipo de proveedor. CUSTOM = protocolo
 * OpenAI-compatible con baseUrl del usuario (obligatoria).
 */
@Singleton
class DefaultLlmPortResolver @Inject constructor(
    private val client: OkHttpClient,
) : LlmPortResolver, ModelListResolver {

    override fun port(provider: Provider): LlmPort = when (provider.type) {
        ProviderType.OPENAI_COMPATIBLE, ProviderType.CUSTOM ->
            OpenAiCompatibleAdapter(client, requireBaseUrl(provider))
        ProviderType.ANTHROPIC ->
            AnthropicAdapter(client, provider.baseUrl ?: DEFAULT_ANTHROPIC)
        ProviderType.GEMINI ->
            GeminiAdapter(client, provider.baseUrl ?: DEFAULT_GEMINI)
    }

    override fun listPort(provider: Provider): ModelListPort = when (provider.type) {
        ProviderType.OPENAI_COMPATIBLE, ProviderType.CUSTOM ->
            OpenAiCompatibleAdapter(client, requireBaseUrl(provider))
        ProviderType.ANTHROPIC ->
            AnthropicAdapter(client, provider.baseUrl ?: DEFAULT_ANTHROPIC)
        ProviderType.GEMINI ->
            GeminiAdapter(client, provider.baseUrl ?: DEFAULT_GEMINI)
    }

    private fun requireBaseUrl(provider: Provider): String =
        provider.baseUrl?.takeIf { it.isNotBlank() }
            ?: throw CreateError.Bad(detail = "El proveedor ${provider.name} necesita una baseUrl")

    companion object {
        private const val DEFAULT_ANTHROPIC = "https://api.anthropic.com"
        private const val DEFAULT_GEMINI = "https://generativelanguage.googleapis.com"
    }
}
