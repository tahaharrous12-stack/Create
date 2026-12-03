import com.create.core.common.result.getOrNull
package com.create.core.security

import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class KeyVaultTest {

    private lateinit var tempDir: java.io.File

    @Before
    fun setUp() {
        tempDir = Files.createTempDirectory("vault-test").toFile()
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    private fun newVault() = KeyVault(SoftwareKeyWrapper(), tempDir)

    @Test
    fun `cifrar y descifrar recuperan el secreto`() {
        val vault = newVault()
        val secret = "nvapi-TEST-NO-ES-UNA-CLAVE-0000000000"
        val sealed = vault.encryptSecret(secret)
        val decrypted = vault.decryptSecret(sealed.ivB64, sealed.ciphertextB64).getOrNull()
        assertEquals(secret, decrypted)
    }

    @Test
    fun `nada en claro toca disco`() {
        val vault = newVault()
        val secret = "nvapi-TEST-NO-ES-UNA-CLAVE-0000000000"
        val sealed = vault.encryptSecret(secret)

        // Recorrer todos los archivos del almacén: el secreto no puede aparecer.
        val allContent = tempDir.walkTopDown().filter { it.isFile }.joinToString("") { it.readText() }
        assertFalse(allContent.contains(secret))
        assertFalse(sealed.ciphertextB64.contains(secret))
    }

    @Test
    fun `la dek se guarda solo envuelta y se reutiliza entre instancias`() {
        val secret = "otro-secreto-9876543210"
        val first = newVault().encryptSecret(secret)
        val decrypted = newVault().decryptSecret(first.ivB64, first.ciphertextB64).getOrNull()
        assertEquals(secret, decrypted)
    }

    @Test
    fun `ciphertext distinto para el mismo secreto`() {
        val vault = newVault()
        val first = vault.encryptSecret("clave")
        val second = vault.encryptSecret("clave")
        assertNotEquals(first.ciphertextB64, second.ciphertextB64)
        assertNotEquals(first.ivB64, second.ivB64)
    }

    @Test
    fun `fingerprint estable y no revela el secreto`() {
        val vault = newVault()
        val secret = "nvapi-TEST-fingerprint-000000000000"
        val fp = vault.fingerprint(secret)
        assertEquals(16, fp.length)
        assertEquals(fp, vault.fingerprint(secret))
        assertFalse(fp.contains(secret))
    }

    @Test
    fun `maskSecret no revela el cuerpo de la clave`() {
        val masked = KeyVault.maskSecret("nvapi-abcdefgh12345678")
        assertTrue(masked.startsWith("nvap"))
        assertTrue(masked.endsWith("5678"))
        assertFalse(masked.contains("abcdefgh"))
    }
}
