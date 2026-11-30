package com.create.core.model

data class Project(
    val id: String,
    val name: String,
    val dirName: String,
    val safUri: String? = null,
    val instructions: String? = null,
    val defaultModelId: String? = null,
    val policyJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
