package com.create.core.security

import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GcmCryptoTest {

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun `cifrado y descifrado hacen ida y vuelta`() {
        val key = newKey()
        val secret = "nvapi-TEST-clave-de-prueba-1234567890"
        val sealed = GcmCrypto.encrypt(key, secret.toByteArray(Charsets.UTF_8))
        val decrypted = String(GcmCrypto.decrypt(key, sealed.iv, sealed.ciphertext), Charsets.UTF_8)
        assertEquals(secret, decrypted)
    }

    @Test
    fun `el iv es aleatorio por cifrado`() {
        val key = newKey()
        val plaintext = "mismo texto".toByteArray()
        val first = GcmCrypto.encrypt(key, plaintext)
        val second = GcmCrypto.encrypt(key, plaintext)
        assertTrue(!first.iv.contentEquals(second.iv))
        assertTrue(!first.ciphertext.contentEquals(second.ciphertext))
    }

    @Test(expected = Exception::class)
    fun `ciphertext alterado falla la autenticacion GCM`() {
        val key = newKey()
        val sealed = GcmCrypto.encrypt(key, "datos".toByteArray())
        val corrupted = sealed.ciphertext.copyOf().also { it[0] = (it[0].toInt() xor 0x01).toByte() }
        GcmCrypto.decrypt(key, sealed.iv, corrupted)
    }
}
