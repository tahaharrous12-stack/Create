package com.create.core.model

/** Entrada de la biblioteca de prompts y comandos "/" (bloque I). */
data class PromptTemplate(
    val id: String,
    val title: String,
    val body: String,
    val category: String = "general",
    val builtin: Boolean = false,
)
