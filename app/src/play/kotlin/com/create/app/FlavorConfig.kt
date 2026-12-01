package com.create.app

import com.create.core.common.policy.ExecutionPolicy

/**
 * Flavor "play": PROHIBIDA la descarga de código ejecutable (regla de la
 * especificación). Los builds APK/AAB no estarán disponibles en este flavor.
 */
object FlavorConfig {

    const val ALLOW_EXECUTABLE_DOWNLOADS = false

    fun apply() {
        ExecutionPolicy.executableDownloadsEnabled = ALLOW_EXECUTABLE_DOWNLOADS
    }
}
