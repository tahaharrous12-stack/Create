plugins {
    id("create.android.library")
}

android {
    namespace = "com.create.core.chat"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:ai"))
    implementation(project(":core:common"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
