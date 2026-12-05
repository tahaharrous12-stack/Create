import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

buildscript {
    configurations.classpath {
        resolutionStrategy.eachDependency {
            // Defensa Code on the Go: 2.27.0 figura en su repo local sin el .jar.
            if (requested.group == "com.google.errorprone" && requested.name == "error_prone_annotations") {
                useVersion("2.36.0")
            }
        }
    }
}

plugins {
    `kotlin-dsl`
}

group = "com.create.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.ksp.gradle.plugin)
    compileOnly(libs.compose.compiler.gradle.plugin)
}

gradlePlugin {
    plugins {
        register("createAndroidApplication") {
            id = "create.android.application"
            implementationClass = "com.create.buildlogic.CreateAndroidApplicationPlugin"
        }
        register("createAndroidLibrary") {
            id = "create.android.library"
            implementationClass = "com.create.buildlogic.CreateAndroidLibraryPlugin"
        }
        register("createAndroidCompose") {
            id = "create.android.compose"
            implementationClass = "com.create.buildlogic.CreateAndroidComposePlugin"
        }
        register("createHilt") {
            id = "create.hilt"
            implementationClass = "com.create.buildlogic.CreateHiltPlugin"
        }
        register("createRoom") {
            id = "create.room"
            implementationClass = "com.create.buildlogic.CreateRoomPlugin"
        }
    }
}
