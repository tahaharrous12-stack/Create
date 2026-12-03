package com.create.data.settings

import com.create.core.ai.ProviderKeyRepository
import com.create.core.common.result.AppResult
import com.create.core.common.result.CreateError
import com.create.core.common.result.runAppResult
import com.create.core.common.settings.SettingsBackup
import com.create.core.common.settings.SettingsRepository
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow

@Serializable
internal data class BackupBlob(
    val saltB64: String,
    val ivB64: String,
    val ciphertextB64: String,
)

@Serializable
internal data class BackupPayload(
    val themeMode: String,
    val language: String,
    val globalInstructions: String,
    val fontScale: Float,
    val autoUpdateToolchains: Boolean,
    val providers: List<BackupProvider>,
)

@Serializable
internal data class BackupProvider(
    val id: String,
    val type: String,
    val name: String,
    val baseUrl: String?,
    val rank: Int,
    val keys: List<BackupKey>,
)

@Serializable
internal data class BackupKey(val label: String, val secret: String)

/**
 * Export/import cifrado con passphrase: PBKDF2-HmacSHA256 (200k) deriva la
 * clave AES-256-GCM. Las claves de API van DENTRO del blob cifrado; nunca en
 * claro en el archivo ni en logs.
 */
class BackupManager @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val providers: ProviderKeyRepository,
) : SettingsBackup {

    override suspend fun export(passphrase: String): AppResult<String> = runAppResult {
        require(passphrase.length >= 8) { "La passphrase debe tener al menos 8 caracteres" }
        val settings = settingsRepository.settings.first()
        val providerList = providers.providers().map { provider ->
            BackupProvider(
                id = provider.id,
                type = provider.type.name,
                name = provider.name,
                baseUrl = provider.baseUrl,
                rank = provider.rank,
                keys = providers.keys(provider.id).map { key ->
                    BackupKey(label = key.label, secret = providers.decryptKey(key.keyId).getOrThrow())
                },
            )
        }
        val payload = BackupPayload(
            themeMode = settings.themeMode.name,
            language = settings.language.name,
            globalInstructions = settings.globalInstructions,
            fontScale = settings.fontScale,
            autoUpdateToolchains = settings.autoUpdateToolchains,
            providers = providerList,
        )
        val salt = ByteArray(16).also(SecureRandom()::nextBytes)
        val iv = ByteArray(12).also(SecureRandom()::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
        val sealed = cipher.doFinal(Json.encodeToString(payload).toByteArray(Charsets.UTF_8))
        Json.encodeToString(
            BackupBlob(
                saltB64 = Base64.getEncoder().encodeToString(salt),
                ivB64 = Base64.getEncoder().encodeToString(iv),
                ciphertextB64 = Base64.getEncoder().encodeToString(sealed),
            ),
        )
    }

    override suspend fun import(passphrase: String, blob: String): AppResult<Unit> = runAppResult {
        val parsed = runCatching { Json.decodeFromString(BackupBlob.serializer(), blob) }
            .getOrElse { throw CreateError.Bad(detail = "Blob de backup inválido") }
        val key = deriveKey(passphrase, Base64.getDecoder().decode(parsed.saltB64))
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            javax.crypto.Cipher.DECRYPT_MODE,
            key,
            javax.crypto.spec.GCMParameterSpec(128, Base64.getDecoder().decode(parsed.ivB64)),
        )
        val plaintext = try {
            cipher.doFinal(Base64.getDecoder().decode(parsed.ciphertextB64))
        } catch (_: javax.crypto.AEADBadTagException) {
            throw CreateError.Auth(detail = "Passphrase incorrecta o backup corrupto")
        }
        val payload = Json.decodeFromString(BackupPayload.serializer(), String(plaintext, Charsets.UTF_8))

        settingsRepository.setThemeMode(
            runCatching { com.create.core.common.settings.ThemeMode.valueOf(payload.themeMode) }
                .getOrDefault(com.create.core.common.settings.ThemeMode.SYSTEM),
        )
        settingsRepository.setLanguage(
            runCatching { com.create.core.common.settings.AppLanguage.valueOf(payload.language) }
                .getOrDefault(com.create.core.common.settings.AppLanguage.SYSTEM),
        )
        settingsRepository.setGlobalInstructions(payload.globalInstructions)
        settingsRepository.setFontScale(payload.fontScale)
        settingsRepository.setAutoUpdateToolchains(payload.autoUpdateToolchains)

        payload.providers.forEach { provider ->
            val type = runCatching { com.create.core.model.ProviderType.valueOf(provider.type) }
                .getOrDefault(com.create.core.model.ProviderType.CUSTOM)
            val created = providers.addProvider(type, provider.name, provider.baseUrl, provider.rank).getOrNull()
                ?: return@forEach
            provider.keys.forEach { keyEntry ->
                providers.addKey(created.id, keyEntry.label, keyEntry.secret)
            }
        }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = javax.crypto.spec.PBEKeySpec(passphrase.toCharArray(), salt, 200_000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    private val Base64 = java.util.Base64
}
