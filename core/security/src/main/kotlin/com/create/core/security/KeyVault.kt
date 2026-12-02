package com.create.core.security

import com.create.core.common.io.AtomicFiles
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import com.create.core.common.result.getOrNull
import com.create.core.common.result.getOrThrow
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.serialization.encodeToString

/**
 * Bóveda de claves de API.
 *
 * - Genera una DEK AES-256 en el primer uso y la guarda SOLO envuelta por la
 *   clave maestra (Keystore), en filesDir/keys/dek.json (escritura atómica).
 * - encryptSecret devuelve IV + ciphertext en Base64: eso es lo único que
 *   toca disco. El secreto en claro vive solo en memoria.
 */
class KeyVault(
    private val wrapper: KeyWrapper,
    private val baseDir: File,
    private val secureRandom: SecureRandom = SecureRandom(),
) {

    data class SealedSecret(val ivB64: String, val ciphertextB64: String)

    private val lock = Any()

    private fun loadOrCreateDek(): SecretKey {
        synchronized(lock) {
            val file = File(baseDir, DEK_FILE)
            if (file.exists()) {
                val text = runCatching { file.readText() }.getOrNull() ?: error("DEK ilegible")
                val wrapped = JsonLineCodec.decode<WrappedKey>(text)
                return wrapper.unwrap(wrapped)
            }
            val generator = KeyGenerator.getInstance("AES")
            generator.init(256, secureRandom)
            val dek = generator.generateKey()
            AtomicFiles.writeText(file, JsonLineCodec.encode(wrapper.wrap(dek)))
            return dek
        }
    }

    private val dek: SecretKey by lazy { loadOrCreateDek() }

    fun encryptSecret(plaintext: String): SealedSecret {
        val sealed = GcmCrypto.encrypt(dek, plaintext.toByteArray(Charsets.UTF_8), random = secureRandom)
        return SealedSecret(
            ivB64 = java.util.Base64.getEncoder().encodeToString(sealed.iv),
            ciphertextB64 = java.util.Base64.getEncoder().encodeToString(sealed.ciphertext),
        )
    }

    fun decryptSecret(ivB64: String, ciphertextB64: String): AppResult<String> = runAppResult {
        val plaintext = GcmCrypto.decrypt(
            dek,
            java.util.Base64.getDecoder().decode(ivB64),
            java.util.Base64.getDecoder().decode(ciphertextB64),
        )
        String(plaintext, Charsets.UTF_8)
    }

    fun fingerprint(secret: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(secret.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    companion object {

        private const val DEK_FILE = "dek.json"

        /** Enmascara un secreto para logs: prefijo + 4 últimos caracteres. */
        fun maskSecret(secret: String): String = when {
            secret.length <= 8 -> "••••"
            else -> secret.take(4) + "…••••" + secret.takeLast(4)
        }
    }
}

/** Codificación JSON mínima para el archivo de la DEK (sin exponer kotlinx fuera). */
internal object JsonLineCodec {

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    inline fun <reified T> encode(value: T): String = json.encodeToString(value)

    inline fun <reified T> decode(text: String): T = json.decodeFromString(text)
}
