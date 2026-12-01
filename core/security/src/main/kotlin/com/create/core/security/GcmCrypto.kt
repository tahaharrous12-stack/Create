package com.create.core.security

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AES-GCM-256 puro (JVM-testable). IV de 12 bytes, tag de 128 bits. */
object GcmCrypto {

    const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128

    data class SealedBytes(val iv: ByteArray, val ciphertext: ByteArray)

    fun encrypt(key: SecretKey, plaintext: ByteArray, aad: ByteArray? = null, random: SecureRandom = SecureRandom()): SealedBytes {
        val iv = ByteArray(IV_LENGTH_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        aad?.let(cipher::updateAAD)
        val ciphertext = cipher.doFinal(plaintext)
        return SealedBytes(iv, ciphertext)
    }

    fun decrypt(key: SecretKey, iv: ByteArray, ciphertext: ByteArray, aad: ByteArray? = null): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
        aad?.let(cipher::updateAAD)
        return cipher.doFinal(ciphertext)
    }
}
