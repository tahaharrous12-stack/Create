package com.create.core.model

/** Estado de una clave de API. AUTH_FAILED se marca con un 401 y se salta. */
enum class KeyStatus {
    HEALTHY,
    AUTH_FAILED,
    DISABLED,
}

data class KeyHealth(
    val keyId: String,
    val providerId: String,
    val label: String,
    val fingerprint: String,
    val status: KeyStatus = KeyStatus.HEALTHY,
    val createdAt: Long,
    val lastErrorCategory: String? = null,
    val lastErrorAt: Long? = null,
)
