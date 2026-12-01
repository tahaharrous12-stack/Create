package com.create.core.ai

import com.create.core.common.result.AppResult
import com.create.core.model.Modality
import com.create.core.model.Provider
import kotlinx.coroutines.flow.Flow

data class RemoteModel(
    val id: String,
    val displayName: String? = null,
    val contextTokens: Long? = null,
    val modality: Modality = Modality.TEXT,
)

/** Puerto de chat de un proveedor. Falla lanzando CreateError; nunca emite Failed. */
interface LlmPort {

    fun stream(request: LlmRequest, apiKey: String): Flow<LlmEvent>
}

/** Puerto de listado de modelos (GET /v1/models y equivalentes). */
interface ModelListPort {

    suspend fun listModels(apiKey: String): AppResult<List<RemoteModel>>
}

/** Resuelve el puerto de chat según el proveedor (adaptador por tipo). */
interface LlmPortResolver {

    fun port(provider: Provider): LlmPort
}

/** Resuelve el puerto de catálogo según el proveedor. */
interface ModelListResolver {

    fun listPort(provider: Provider): ModelListPort
}
