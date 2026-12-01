package com.create.data.db

import com.create.core.model.Chat
import com.create.core.model.KeyHealth
import com.create.core.model.Project
import com.create.core.model.UsageEntry
import com.create.data.db.entity.ApiKeyEntity
import com.create.data.db.entity.ChatEntity
import com.create.data.db.entity.ModelEntity
import com.create.data.db.entity.ProjectEntity
import com.create.data.db.entity.ProviderEntity
import com.create.data.db.entity.UsageLedgerEntity
import com.create.core.model.ModelInfo
import com.create.core.model.Provider

fun ProjectEntity.asExternalModel(): Project = Project(
    id = id,
    name = name,
    dirName = dirName,
    safUri = safUri,
    instructions = instructions,
    defaultModelId = defaultModelId,
    policyJson = policyJson,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Project.asEntity(): ProjectEntity = ProjectEntity(
    id = id,
    name = name,
    dirName = dirName,
    safUri = safUri,
    instructions = instructions,
    defaultModelId = defaultModelId,
    policyJson = policyJson,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun ChatEntity.asExternalModel(): Chat = Chat(
    id = id,
    projectId = projectId,
    title = title,
    mode = mode,
    providerId = providerId,
    modelId = modelId,
    pinned = pinned,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun Chat.asEntity(): ChatEntity = ChatEntity(
    id = id,
    projectId = projectId,
    title = title,
    mode = mode,
    providerId = providerId,
    modelId = modelId,
    pinned = pinned,
    archived = archived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun UsageLedgerEntity.asExternalModel(): UsageEntry = UsageEntry(
    id = id,
    ts = ts,
    providerId = providerId,
    modelId = modelId,
    chatId = chatId,
    kind = kind,
    inputTokens = inputTokens,
    outputTokens = outputTokens,
    costUsd = costUsd,
)

fun ProviderEntity.asExternalModel(): Provider = Provider(
    id = id,
    type = type,
    name = name,
    baseUrl = baseUrl,
    enabled = enabled,
    rank = rank,
)

fun Provider.asEntity(preset: String?, createdAt: Long, updatedAt: Long): ProviderEntity = ProviderEntity(
    id = id,
    type = type,
    name = name,
    baseUrl = baseUrl,
    enabled = enabled,
    rank = rank,
    preset = preset,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun ModelEntity.asExternalModel(): ModelInfo = ModelInfo(
    id = modelId,
    providerId = providerId,
    displayName = displayName,
    modality = modality,
    capabilities = capabilities,
    contextTokens = contextTokens,
    inputPricePer1M = inputPricePer1M,
    outputPricePer1M = outputPricePer1M,
    rank = rank,
    enabled = enabled,
)

fun ModelInfo.asEntity(providerId: String, rankEdited: Boolean): ModelEntity = ModelEntity(
    providerId = providerId,
    modelId = id,
    displayName = displayName,
    modality = modality,
    capabilities = capabilities,
    contextTokens = contextTokens,
    inputPricePer1M = inputPricePer1M,
    outputPricePer1M = outputPricePer1M,
    rank = rank,
    enabled = enabled,
    rankEdited = rankEdited,
)

fun ApiKeyEntity.asKeyHealth(): KeyHealth = KeyHealth(
    keyId = id,
    providerId = providerId,
    label = label,
    fingerprint = fingerprint,
    status = status,
    createdAt = createdAt,
    lastErrorCategory = lastErrorCategory,
    lastErrorAt = lastErrorAt,
)
