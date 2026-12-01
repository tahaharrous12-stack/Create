package com.create.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.create.core.ai.ProviderKeyRepository
import com.create.core.common.boot.BootGuard
import com.create.core.common.coroutines.ApplicationScope
import com.create.core.common.policy.ExecutionPolicy
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Único lugar donde se permite lateinit (regla del proyecto). Arranca el preset
 * de NVIDIA en segundo plano; los procesos aislados :agent/:sandbox/:game se
 * declaran en los manifiestos de :agent y :game.
 */
@HiltAndroidApp
class CreateApplication : Application(), Configuration.Provider {

    @Inject lateinit var providers: ProviderKeyRepository

    @Inject lateinit var hiltWorkerFactory: HiltWorkerFactory

    lateinit var bootGuard: BootGuard
        private set

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        FlavorConfig.apply()

        // Modo seguro tras 2 arranques fallidos (bloque I).
        bootGuard = BootGuard(File(filesDir, "boot_state"))
        bootGuard.registerStartup()
        if (bootGuard.shouldEnterSafeMode()) {
            ExecutionPolicy.safeMode = true
        }

        if (!ExecutionPolicy.safeMode) {
            applicationScope.launch {
                providers.ensureNvidiaPreset()
            }
        }
    }

    /** La UI llama al llegar a su primer frame estable: el arranque fue sano. */
    fun onStartupHealthy() {
        bootGuard.markHealthy()
        ExecutionPolicy.safeMode = false
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(hiltWorkerFactory)
            .build()
}
