package com.create.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Plugin Hilt de Create: aplica KSP + Hilt y añade las dependencias base.
 * Los @Module de los módulos core/data usan este plugin.
 */
class CreateHiltPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.google.devtools.ksp")
            pluginManager.apply("com.google.dagger.hilt.android")

            dependencies {
                add("implementation", libs.findLibrary("hilt-android").get())
                // hilt-android (annotations: @Singleton, @InstallIn, @HiltViewModel) on ksp classpath
                // for KSP to see them; hilt-compiler is the processor
                add("ksp", libs.findLibrary("hilt-android").get())
                add("ksp", libs.findLibrary("hilt-compiler").get())
            }
        }
    }
}
