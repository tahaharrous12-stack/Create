package com.create.core.model

enum class BuildStatus {
    PENDING,
    COMPILING,
    READY,
    ERROR,
    CANCELLED,
}

enum class BuildTarget {
    WEB_HTML5,
    APK_DEBUG,
    APK_RELEASE,
    AAB,
}

data class BuildInfo(
    val id: String,
    val appId: String,
    val target: BuildTarget,
    val status: BuildStatus = BuildStatus.PENDING,
    val versionName: String? = null,
    val startedAt: Long,
    val endedAt: Long? = null,
    val sha256: String? = null,
    val sizeBytes: Long? = null,
    val logPath: String? = null,
)
