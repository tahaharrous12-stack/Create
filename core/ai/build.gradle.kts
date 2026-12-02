plugins {
    id("create.android.library")
    id("create.hilt")
}

android {
    namespace = "com.create.core.ai"
}

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
