package com.create.app

import com.create.core.common.policy.ExecutionPolicy

/** Flavor "full" (GitHub/F-Droid): la descarga de toolchains está permitida. */
object FlavorConfig {

    const val ALLOW_EXECUTABLE_DOWNLOADS = true

    fun apply() {
        ExecutionPolicy.executableDownloadsEnabled = ALLOW_EXECUTABLE_DOWNLOADS
    }
}
