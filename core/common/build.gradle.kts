plugins {
    id("create.android.library")
    id("create.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.create.core.common"
}

dependencies {
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
