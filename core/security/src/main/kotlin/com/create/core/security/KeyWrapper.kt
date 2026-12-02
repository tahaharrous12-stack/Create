package com.create.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.Serializable

@Serializable
data class WrappedKey(val ivB64: String, val wrappedB64: String)

/**
 * Envuelve/desenvuelve la DEK con una clave maestra. La implementación Android
 * usa AndroidKeyStore (la maestra nunca sale del hardware); la de software solo
 * para pruebas.
 */
interface KeyWrapper {

    fun wrap(raw: SecretKey): WrappedKey

    fun unwrap(wrapped: WrappedKey): SecretKey
}

/** Clave maestra AES-256-GCM en AndroidKeyStore, no exportable. */
class AndroidKeystoreKeyWrapper(
    private val alias: String = DEFAULT_ALIAS,
) : KeyWrapper {

    private fun masterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    override fun wrap(raw: SecretKey): WrappedKey {
        val cipher = javax.crypto.Cipher.getInstance(GcmCrypto.TRANSFORMATION)
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, masterKey())
        val sealed = cipher.doFinal(raw.encoded)
        return WrappedKey(
            ivB64 = java.util.Base64.getEncoder().encodeToString(cipher.iv),
            wrappedB64 = java.util.Base64.getEncoder().encodeToString(sealed),
        )
    }

    override fun unwrap(wrapped: WrappedKey): SecretKey {
        val cipher = javax.crypto.Cipher.getInstance(GcmCrypto.TRANSFORMATION)
        cipher.init(javax.crypto.Cipher.DECRYPT_MODE, masterKey())
        val raw = cipher.unwrap(
            java.util.Base64.getDecoder().decode(wrapped.wrappedB64),
            "AES",
            javax.crypto.Cipher.SECRET_KEY,
        ) as SecretKey
        return raw
    }

    companion object {
        const val DEFAULT_ALIAS = "create_master_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    }
}

/** SOLO para pruebas y demostraciones: envuelve con una clave en memoria. */
class SoftwareKeyWrapper : KeyWrapper {

    private val master: SecretKey = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")

    override fun wrap(raw: SecretKey): WrappedKey {
        val sealed = GcmCrypto.encrypt(master, raw.encoded)
        return WrappedKey(
            ivB64 = java.util.Base64.getEncoder().encodeToString(sealed.iv),
            wrappedB64 = java.util.Base64.getEncoder().encodeToString(sealed.ciphertext),
        )
    }

    override fun unwrap(wrapped: WrappedKey): SecretKey {
        val raw = GcmCrypto.decrypt(
            master,
            java.util.Base64.getDecoder().decode(wrapped.ivB64),
            java.util.Base64.getDecoder().decode(wrapped.wrappedB64),
        )
        return SecretKeySpec(raw, "AES")
    }
}
