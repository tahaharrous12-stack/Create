package com.create.core.model

enum class JobKind {
    IMAGE,
    VIDEO,
}

enum class JobStatus {
    PENDING,
    RUNNING,
    DONE,
    ERROR,
    CANCELLED,
}

/** Job asíncrono de Auto Image / Auto Video (WorkManager en el bloque G). */
data class AsyncJob(
    val id: String,
    val kind: JobKind,
    val providerId: String? = null,
    val modelId: String? = null,
    val status: JobStatus = JobStatus.PENDING,
    val requestJson: String = "{}",
    val resultPath: String? = null,
    val errorJson: String? = null,
    val attempts: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)
