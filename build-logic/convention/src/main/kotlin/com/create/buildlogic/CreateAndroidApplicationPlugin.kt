package com.create.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/**
 * Plugin de aplicación Android de Create.
 *
 * - Flavors sobre la dimensión "distribution": "full" (GitHub/F-Droid, con
 *   toolchains y plugins) y "play" (sin descarga de código ejecutable).
 * - Compatibilidad con páginas de 16 KB del NDK: con AGP >= 8.5.1 y compileSdk 35
 *   los .so se alinean a 16 KB por defecto; useLegacyPackaging=false mantiene el
 *   empaquetado sin comprimir y alineado.
 */
class CreateAndroidApplicationPlugin : Plugin<Project> {

    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("com.android.application")
            pluginManager.apply("org.jetbrains.kotlin.android")

            extensions.configure<ApplicationExtension> {
                applyCommonApplicationOptions()

                buildTypes {
                    debug {
                        isMinifyEnabled = false
                    }
                    release {
                        // Endurecimiento (bloque I): R8 + shrinkResources con reglas revisadas.
                        isMinifyEnabled = true
                        isShrinkResources = true
                        proguardFiles(
                            getDefaultProguardFile("proguard-android-optimize.txt"),
                            "proguard-rules.pro",
                        )
                    }
                }

                // Lint informativo en releases: no bloquea el pipeline; los
                // hallazgos críticos se revisan en el paso de tests.
                lint {
                    abortOnError = false
                    checkReleaseBuilds = false
                }

                flavorDimensions += "distribution"
                productFlavors {
                    create("full") {
                        dimension = "distribution"
                    }
                    create("play") {
                        dimension = "distribution"
                    }
                }
            }

            configureKotlinAndroid()
        }
    }
}
