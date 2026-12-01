package com.create.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.create.core.model.Capability
import com.create.core.model.Modality

/**
 * Catálogo de modelos por proveedor. rank es editable (rankEdited marca las
 * ediciones del usuario para no sobrescribirlas al refrescar desde /v1/models).
 */
@Entity(
    tableName = "models",
    foreignKeys = [
        ForeignKey(
            entity = ProviderEntity::class,
            parentColumns = ["id"],
            childColumns = ["providerId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("providerId"), Index(value = ["providerId", "modelId"], unique = true)],
)
data class ModelEntity(
    @PrimaryKey(autoGenerate = true) val rowId: Long = 0,
    val providerId: String,
    val modelId: String,
    val displayName: String,
    val modality: Modality = Modality.TEXT,
    val capabilities: Set<Capability> = emptySet(),
    val contextTokens: Long = 0,
    val inputPricePer1M: Double? = null,
    val outputPricePer1M: Double? = null,
    val rank: Int = 0,
    val enabled: Boolean = true,
    val rankEdited: Boolean = false,
)
