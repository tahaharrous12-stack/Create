package com.create.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Único lugar donde se permite lateinit (regla del proyecto). Los procesos
 * aislados :agent, :sandbox y :game se declaran aquí en los bloques E y F.
 */
@HiltAndroidApp
class CreateApplication : Application()
