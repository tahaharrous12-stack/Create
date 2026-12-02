plugins {
    id("create.android.library")
    id("create.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.create.data.files"
}

dependencies {
    implementation(project(":core:chat"))
    implementation(project(":core:common"))
    implementation(project(":data:db"))

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    // Hilt KSP processor needs the compiler on its classpath
    ksp(libs.hilt.compiler)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
