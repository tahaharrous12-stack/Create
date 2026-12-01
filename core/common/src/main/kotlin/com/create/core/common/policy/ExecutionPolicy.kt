package com.create.core.common.policy

/**
 * Política de ejecución dependiente del flavor y de los ajustes.
 * - Flavor "full": descarga de código ejecutable permitida (toolchains).
 * - Flavor "play": PROHIBIDA por diseño (regla de la especificación).
 */
object ExecutionPolicy {

    @Volatile
    var executableDownloadsEnabled: Boolean = true

    @Volatile
    var autoUpdateToolchains: Boolean = false

    /** Modo seguro tras 2 arranques fallidos: funcionalidad reducida, sin red del agente. */
    @Volatile
    var safeMode: Boolean = false

    /** Kill switch del catálogo remoto: un índice inválido lo activa. */
    @Volatile
    var remoteCatalogBlocked: Boolean = false
}
