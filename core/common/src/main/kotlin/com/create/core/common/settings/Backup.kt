package com.create.core.common.settings

import com.create.core.common.result.AppResult

/**
 * Exportar/importar configuración cifrada con passphrase (regla de la
 * especificación). El blob incluye ajustes, proveedores, catálogo, prompts y
 * CLAVES de API re-cifradas con una clave derivada de la passphrase
 * (PBKDF2-HmacSHA256 + AES-GCM). Nunca viaja en claro.
 */
interface SettingsBackup {

    suspend fun export(passphrase: String): AppResult<String>

    suspend fun import(passphrase: String, blob: String): AppResult<Unit>
}
