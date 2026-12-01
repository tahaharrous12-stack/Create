package com.create.app

import android.app.Application
import com.create.core.ai.ProviderKeyRepository
import com.create.core.common.coroutines.ApplicationScope
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Único lugar donde se permite lateinit (regla del proyecto). Arranca el preset
 * de NVIDIA en segundo plano; los procesos aislados :agent/:sandbox/:game se
 * declaran aquí en los bloques E y F.
 */
@HiltAndroidApp
class CreateApplication : Application() {

    @Inject lateinit var providers: ProviderKeyRepository

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        FlavorConfig.apply()
        applicationScope.launch {
            providers.ensureNvidiaPreset()
        }
    }
}
