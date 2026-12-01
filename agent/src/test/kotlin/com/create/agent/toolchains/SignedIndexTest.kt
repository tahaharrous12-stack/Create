package com.create.agent.toolchains

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Usa Ed25519 nativo del JDK (17 en CI). En dispositivo API 33+ funciona igual;
 * en 26–32 cae al proveedor i2p empaquetado (mismo algoritmo).
 */
class SignedIndexTest {

    private val keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()

    @After
    fun tearDown() {
        SignedIndex.trustedPublicKeyBase64 = "PLACEHOLDER_SET_AT_BUILD"
    }

    private fun sign(payload: ByteArray): String {
        val engine = Signature.getInstance("Ed25519")
        engine.initSign(keyPair.private)
        engine.update(payload)
        return Base64.getEncoder().encodeToString(engine.sign())
    }

    private fun canonicalJson(signature: String): String {
        val index = SignedIndex.Index(
            packages = listOf(
                SignedIndex.PackageEntry(
                    id = "python",
                    name = "Python",
                    version = "3.12.4",
                    url = "https://www.python.org/ftp/python/3.12.4/pkg.zip",
                    sha256 = "a".repeat(64),
                    smoke = "python --version",
                ),
            ),
            signature = signature,
        )
        return Json { ignoreUnknownKeys = true }.encodeToString(SignedIndex.Index.serializer(), index)
    }

    @Test
    fun `índice con firma válida se acepta`() {
        SignedIndex.trustedPublicKeyBase64 = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        val parsed = SignedIndex.parse(canonicalJson(sign(canonicalJson("").toByteArray())))
        assertTrue(parsed is AppResult.Success)
        assertEquals("python", (parsed as AppResult.Success).data.packages.single().id)
        assertEquals("3.12.4", parsed.data.toSpecs().single().version)
    }

    @Test
    fun `índice con firma inválida se rechaza completo`() {
        SignedIndex.trustedPublicKeyBase64 = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        val parsed = SignedIndex.parse(canonicalJson("AAAA"))
        assertTrue(parsed is AppResult.Failure)
        assertTrue((parsed as AppResult.Failure).error.messageText.contains("INVÁLIDA"))
    }

    @Test
    fun `sin clave de confianza el índice remoto no se acepta (kill switch)`() {
        val parsed = SignedIndex.parse(canonicalJson(sign(canonicalJson("").toByteArray())))
        assertTrue(parsed is AppResult.Failure)
    }

    @Test
    fun `verificación helper firma y valida`() {
        SignedIndex.trustedPublicKeyBase64 = Base64.getEncoder().encodeToString(keyPair.public.encoded)
        val payload = "hola-create".toByteArray()
        val signature = sign(payload)
        assertTrue(SignedIndex.verify(payload, signature))
        assertFalse(SignedIndex.verify(payload + 1, signature))
    }
}
