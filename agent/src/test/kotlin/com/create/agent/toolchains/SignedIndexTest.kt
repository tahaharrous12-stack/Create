package com.create.agent.toolchains

import java.security.Signature
import java.util.Base64
import net.i2p.crypto.eddsa.EdDSAPrivateKey
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SignedIndexTest {

    private val seed = ByteArray(32) { (it * 7 + 3).toByte() }
    private val privateKey = EdDSAPrivateKey(EdDSAPrivateKeySpec(seed, EdDSANamedCurveTable.getByName("Ed25519")))

    @After
    fun tearDown() {
        SignedIndex.trustedPublicKeyBase64 = "PLACEHOLDER_SET_AT_BUILD"
    }

    private fun sign(payload: ByteArray): String {
        val engine = EdDSAEngine()
        engine.initSign(privateKey)
        engine.update(payload)
        return Base64.getEncoder().encodeToString(engine.sign())
    }

    private fun indexJson(signature: String): String {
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
        val json = Json { ignoreUnknownKeys = true }
        return json.encodeToString(SignedIndex.Index.serializer(), index)
    }

    @Test
    fun `índice con firma válida se acepta`() {
        val canonical = Json { ignoreUnknownKeys = true }
            .encodeToString(SignedIndex.Index.serializer(), SignedIndex.Index(packages = listOf(
                SignedIndex.PackageEntry(
                    id = "python", name = "Python", version = "3.12.4",
                    url = "https://www.python.org/ftp/python/3.12.4/pkg.zip",
                    sha256 = "a".repeat(64), smoke = "python --version",
                ),
            ), signature = ""))
        val signature = sign(canonical.toByteArray())
        SignedIndex.trustedPublicKeyBase64 = Base64.getEncoder().encodeToString(privateKey.Abyte)

        val parsed = SignedIndex.parse(indexJson(signature))
        assertTrue(parsed is AppResult.Success)
        assertEquals("python", (parsed as AppResult.Success).data.packages.single().id)
        val specs = parsed.data.toSpecs()
        assertEquals("3.12.4", specs.single().version)
    }

    @Test
    fun `índice con firma inválida se rechaza completo`() {
        SignedIndex.trustedPublicKeyBase64 = Base64.getEncoder().encodeToString(privateKey.Abyte)
        val parsed = SignedIndex.parse(indexJson("AAAA"))
        assertTrue(parsed is AppResult.Failure)
        assertTrue((parsed as AppResult.Failure).error.messageText.contains("INVÁLIDA"))
    }

    @Test
    fun `sin clave de confianza el índice remoto no se acepta (kill switch)`() {
        val canonical = Json { ignoreUnknownKeys = true }
            .encodeToString(SignedIndex.Index.serializer(), SignedIndex.Index(signature = ""))
        val signature = sign(canonical.toByteArray())
        // Clave de confianza = placeholder (release sin clave configurada).
        val parsed = SignedIndex.parse(indexJson(signature))
        assertTrue(parsed is AppResult.Failure)
    }

    @Test
    fun `verificación helper firma y valida`() {
        SignedIndex.trustedPublicKeyBase64 = Base64.getEncoder().encodeToString(privateKey.Abyte)
        val payload = "hola-create".toByteArray()
        assertTrue(SignedIndex.verify(payload, sign(payload)))
        assertFalse(SignedIndex.verify(payload + 1, sign(payload)))
    }
}
