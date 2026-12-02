package com.create.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/**
 * Plugin Compose de Create.
 *
 * Con Kotlin 2.x el compilador de Compose se activa aplicando el plugin
 * `org.jetbrains.kotlin.plugin.compose`; `buildFeatures.compose` ya no es
 * necesario (AGP lo ignora y avisa). Esto evita configurar extensiones
 * específicas de app vs library y funciona igual en ambos tipos de módulo.
 */
class CreateAndroidComposePlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

            dependencies {
                val bom = libs.findLibrary("androidx-compose-bom").get()
                add("implementation", platform(bom))
                add("implementation", libs.findLibrary("androidx-compose-ui").get())
                add("implementation", libs.findLibrary("androidx-compose-ui-graphics").get())
                add("implementation", libs.findLibrary("androidx-compose-ui-tooling-preview").get())
                add("implementation", libs.findLibrary("androidx-compose-material3").get())
                add("androidTestImplementation", platform(bom))
                add("debugImplementation", libs.findLibrary("androidx-compose-ui-tooling").get())
            }
        }
    }
}
