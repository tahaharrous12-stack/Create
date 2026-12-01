package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.create.core.model.ProviderType

@Entity(tableName = "providers")
data class ProviderEntity(
    @PrimaryKey val id: String,
    val type: ProviderType,
    val name: String,
    val baseUrl: String? = null,
    val enabled: Boolean = true,
    val rank: Int = 0,
    /** Tag del preset de origen ("NVIDIA") para validaciones de claves. */
    val preset: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
)
