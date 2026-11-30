package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val dirName: String,
    val safUri: String? = null,
    val instructions: String? = null,
    val defaultModelId: String? = null,
    val policyJson: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
