plugins {
    id("create.android.library")
    id("create.android.compose")
    id("create.hilt")
}

android {
    namespace = "com.create.feature.autoimage"
}

dependencies {
    implementation(project(":core:ai"))
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:designsystem"))

    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.coil)
}
