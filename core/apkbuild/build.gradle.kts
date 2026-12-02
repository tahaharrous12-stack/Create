plugins {
    id("create.android.library")
    id("create.hilt")
}

android {
    namespace = "com.create.core.apkbuild"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:security"))
    api(project(":core:model"))

    // Parcheo de AndroidManifest.xml binario + tabla de recursos (Vía B).
    implementation(libs.arsclib)
    // Firma v2/v3 y verificación (librería oficial de Google, la misma de apksigner).
    implementation(libs.apksig)
    // Generación del certificado autofirmado del keystore por app.
    implementation(libs.bcpkix)

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
}
