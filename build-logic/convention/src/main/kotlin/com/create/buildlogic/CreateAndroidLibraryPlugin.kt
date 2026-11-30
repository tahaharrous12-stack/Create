package com.create.buildlogic

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Plugin de librería Android de Create. Sin flavors: los módulos de librería
 * comparten "main" y el comportamiento por flavor vive en :app / :agent.
 */
class CreateAndroidLibraryPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.library")
            pluginManager.apply("org.jetbrains.kotlin.android")

            extensions.configure<LibraryExtension> {
                applyCommonLibraryOptions()

                buildTypes {
                    release {
                        isMinifyEnabled = false
                    }
                }
            }

            configureKotlinAndroid()
        }
    }
}
