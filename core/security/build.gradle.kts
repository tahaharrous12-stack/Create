plugins {
    id("create.android.library")
    id("create.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.create.core.security"
}

dependencies {
    implementation(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
}
