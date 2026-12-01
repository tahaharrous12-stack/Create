plugins {
    id("create.android.application")
    id("create.android.compose")
    id("create.hilt")
}

android {
    namespace = "com.create.app"

    defaultConfig {
        applicationId = "com.create.app"

        // Versión definida en UN ÚNICO SITIO: gradle.properties (create.*).
        versionCode = findProperty("create.versionCode")?.toString()?.toIntOrNull() ?: 1
        versionName = findProperty("create.versionName")?.toString() ?: "1.0.0"
    }

    // ABIs: el APK universal cubre todos los dispositivos; los splits preparan el
    // terreno para librerías nativas futuras (Chaquopy/Godot). Hoy no hay .so en
    // el proyecto, así que los tres APK son equivalentes en contenido y tamaño;
    // en cuanto se añadan .so, el split evita arrastrar ABIs innecesarias.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    // 16 KB: las .so futuras se alinean a 16 KB automáticamente (AGP ≥ 8.5.1 con
    // compileSdk 35 y useLegacyPackaging=false, fijado en el plugin de convención).
    // Verificación: zipalign -c -v -P 16 4 <apk> | grep '\.so'
    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "META-INF/versions/9/OSGI-INF/MANIFEST.MF",
            )
        }
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))

    implementation(project(":feature:chat"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:projects"))
    implementation(project(":feature:code"))
    implementation(project(":feature:autoimage"))
    implementation(project(":feature:autovideo"))
    implementation(project(":feature:apps"))
    implementation(project(":game"))

    // Solo para la agregación de DI (Hilt); la UI no usa data directamente.
    implementation(project(":data:chats"))
    implementation(project(":data:settings"))
    implementation(project(":data:providers"))
    implementation(project(":agent"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
}
