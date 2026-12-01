package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.create.core.model.KeyStatus

/**
 * Clave de API CIFRADA. En disco solo hay ciphertextB64 + ivB64 (AES-GCM con la
 * DEK envuelta por Keystore); el secreto en claro nunca llega a la base de datos.
 */
@Entity(
    tableName = "api_keys",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("providerId"), Index(value = ["providerId", "fingerprint"], unique = true)],
)
data class ApiKeyEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val label: String,
    val fingerprint: String,
    val ciphertextB64: String,
    val ivB64: String,
    val status: KeyStatus = KeyStatus.HEALTHY,
    val lastErrorCategory: String? = null,
    val lastErrorAt: Long? = null,
    val createdAt: Long,
)
