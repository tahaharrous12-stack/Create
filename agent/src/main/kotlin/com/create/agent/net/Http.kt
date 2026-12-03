import com.create.core.common.result.getOrNull
package com.create.agent.net

import java.io.BufferedReader
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Configuración JSON compartida de los adaptadores. */
object AgentJson {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }
}

/**
 * Lector SSE mínimo: entrega pares (event, data) por bloque vacío.
 * Es inline para que el lambda pueda emitir en Flows del llamador.
 */
object Sse {

    inline fun events(reader: BufferedReader, onEvent: (eventName: String, data: String) -> Boolean) {
        var eventName = ""
        val data = StringBuilder()
        var active = true
        reader.useLines { lines ->
            for (raw in lines) {
                if (!active) break
                val line = raw.trimEnd('\r')
                when {
                    line.startsWith("event:") -> eventName = line.removePrefix("event:").trim()
                    line.startsWith("data:") -> data.append(line.removePrefix("data:").trim())
                    line.isBlank() -> {
                        if (data.isNotEmpty()) {
                            active = onEvent(eventName, data.toString())
                            eventName = ""
                            data.setLength(0)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clasificación de respuestas HTTP de error → CreateError, según el contrato
 * AUTH, RATE_LIMIT, QUOTA, CONTEXT, MODEL, SERVER, NETWORK, FILTER, BAD.
 */
object HttpErrorMapper {

    fun fromResponse(code: Int, body: String?, retryAfterHeader: String? = null): CreateError {
        val message = extractMessage(body)
        val retryAfter = retryAfterHeader?.trim()?.toLongOrNull()
        return when {
            code == 401 || code == 403 -> CreateError.Auth(detail = message)
            code == 429 -> CreateError.RateLimit(retryAfterSeconds = retryAfter)
            code == 402 -> CreateError.Quota(detail = message)
            code == 404 -> CreateError.Model(detail = message)
            code == 400 -> classifyBadRequest(message)
            code in 500..599 -> CreateError.Server(code = code, detail = message)
            else -> CreateError.Bad(detail = message ?: "HTTP $code")
        }
    }

    private fun classifyBadRequest(message: String?): CreateError {
        val lower = (message ?: "").lowercase()
        return when {
            "context" in lower && ("length" in lower || "maximum" in lower || "token" in lower) ->
                CreateError.ContextWindow()
            "content" in lower && ("filter" in lower || "safety" in lower || "blocked" in lower) ->
                CreateError.Filter(detail = message)
            else -> CreateError.Bad(detail = message)
        }
    }

    private fun extractMessage(body: String?): String? {
        if (body.isNullOrBlank()) return null
        val parsed = runCatching { AgentJson.json.parseToJsonElement(body).jsonObject }.getOrNull()
        val fromJson = parsed?.let { obj ->
            val error = obj["error"]
            when {
                error is JsonObject -> ((error["message"] ?: error["status"]) as? JsonPrimitive)?.content
                else -> (obj["message"] as? JsonPrimitive)?.content
            }
        }
        return fromJson?.takeIf { it.isNotBlank() } ?: body.take(200)
    }
}
