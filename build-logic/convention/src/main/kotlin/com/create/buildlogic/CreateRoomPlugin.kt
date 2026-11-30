package com.create.buildlogic

import com.google.devtools.ksp.gradle.KspExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/**
 * Plugin Room de Create: aplica KSP, añade el procesador Room y exporta el
 * esquema a <módulo>/schemas para migraciones verificables.
 */
class CreateRoomPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.google.devtools.ksp")

            extensions.configure<KspExtension> {
                arg("room.schemaLocation", "$projectDir/schemas")
            }

            dependencies {
                add("ksp", libs.findLibrary("room-compiler").get())
            }
        }
    }
}
