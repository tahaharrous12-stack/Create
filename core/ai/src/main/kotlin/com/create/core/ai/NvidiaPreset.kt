package com.create.core.ai

/**
 * Preset del proveedor NVIDIA (API OpenAI-compatible).
 * - Las claves usan el prefijo "nvapi-".
 * - El catálogo se carga dinámicamente desde GET /v1/models.
 * - Ranking inicial editable; los IDs que no existan en /v1/models se omiten
 *   sin error (se aplica en ModelCatalogRepository.applyRemoteModels).
 */
object NvidiaPreset {

    const val PROVIDER_ID = "nvidia"
    const val PROVIDER_NAME = "NVIDIA"
    const val PRESET_TAG = "NVIDIA"
    const val BASE_URL = "https://integrate.api.nvidia.com/v1"
    const val KEY_PREFIX = "nvapi-"

    /** Ranking inicial editable desde Ajustes → Modelos. */
    val RANKED_MODEL_IDS: List<String> = listOf(
        "z-ai/glm-5.3",
        "z-ai/glm-4.7",
        "qwen/qwen3-coder-480b-a35b-instruct",
        "minimaxai/minimax-m2.7",
        "mistralai/devstral-2-123b-instruct-2512",
    )

    /** Rank de preset para un modelo (null si no está en el ranking). */
    fun presetRankOf(modelId: String): Int? = RANKED_MODEL_IDS.indexOf(modelId).takeIf { it >= 0 }

    fun isValidKeyFormat(secret: String): Boolean = secret.startsWith(KEY_PREFIX) && secret.length > KEY_PREFIX.length
}
