package com.create.agent.toolchains

import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec

/**
 * Índice firmado Ed25519 (toolchains y actualizaciones de la app).
 *
 * - Firma verificada con Ed25519 nativo (JDK 15+/Android 13+); en Android
 *   antiguos cae al proveedor i2p incluido en la app.
 * - Firma inválida o clave no configurada → índice RECHAZADO completo
 *   (kill switch del catálogo remoto; queda el catálogo builtin/allowlist).
 */
object SignedIndex {

    /** Clave pública Ed25519 (raw 32 bytes, b64). En release se inyecta en build. */
    @Volatile
    var trustedPublicKeyBase64: String = "PLACEHOLDER_SET_AT_BUILD"

    @Serializable
    data class Index(
        val packages: List<PackageEntry> = emptyList(),
        val signature: String = "",
    )

    @Serializable
    data class PackageEntry(
        val id: String,
        val name: String,
        val version: String,
        val url: String,
        val sha256: String,
        val smoke: String,
        val requires: List<RequirementEntry> = emptyList(),
    )

    @Serializable
    data class RequirementEntry(val packageId: String, val minVersion: String)

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): AppResult<Index> = runAppResult {
        val index = json.decodeFromString(Index.serializer(), text)
        val payload = json.encodeToString(Index.serializer(), index.copy(signature = ""))
        require(verify(payload.toByteArray(Charsets.UTF_8), index.signature)) {
            "Índice con firma Ed25519 INVÁLIDA: rechazado completo"
        }
        index
    }

    fun verify(payload: ByteArray, signatureBase64: String): Boolean = runCatching {
        val publicKey = decodePublicKey(Base64.getDecoder().decode(trustedPublicKeyBase64))
        val engine = newSignature()
        engine.initVerify(publicKey)
        engine.update(payload)
        engine.verify(Base64.getDecoder().decode(signatureBase64))
    }.getOrDefault(false)

    fun Index.toSpecs(): List<ToolchainSpec> = packages.map { entry ->
        ToolchainSpec(
            id = entry.id,
            name = entry.name,
            version = entry.version,
            downloadUrl = entry.url,
            sha256 = entry.sha256,
            smokeCommand = entry.smoke,
            requires = entry.requires.map { ToolchainSpec.Requirement(it.packageId, it.minVersion) },
        )
    }

    internal fun newSignature(): Signature = try {
        Signature.getInstance("Ed25519")
    } catch (_: Exception) {
        EdDSAEngine()
    }

    internal fun decodePublicKey(encoded: ByteArray): PublicKey = runCatching {
        KeyFactory.getInstance("Ed25519").generatePublic(java.security.spec.X509EncodedKeySpec(encoded))
    }.getOrElse {
        require(encoded.size == 32) { "Clave pública Ed25519 inválida" }
        val curve = EdDSANamedCurveTable.getByName("Ed25519")
        EdDSAPublicKey(EdDSAPublicKeySpec(encoded, curve))
    }
}
