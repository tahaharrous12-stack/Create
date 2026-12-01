package com.create.core.chat

/** Tipos de artefacto. HTML se previsualiza en WebView aislada. */
enum class ArtifactKind {
    CODE,
    HTML,
    DOCUMENT,
}

data class Artifact(
    val id: String,
    val chatId: String,
    val title: String,
    val kind: ArtifactKind,
    val language: String? = null,
    val versionCount: Int = 1,
    val updatedAt: Long,
)

data class ArtifactVersion(
    val version: Int,
    val content: String,
    val createdAt: Long,
)
