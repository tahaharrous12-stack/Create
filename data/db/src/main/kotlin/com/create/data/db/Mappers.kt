package com.create.data.db

import com.create.core.model.Chat
import com.create.core.model.Project
import com.create.core.model.UsageEntry
import com.create.data.db.entity.ChatEntity
import com.create.data.db.entity.ProjectEntity
import com.create.data.db.entity.UsageLedgerEntity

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
