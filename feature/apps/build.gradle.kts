plugins {
    id("create.android.library")
    id("create.android.compose")
    id("create.hilt")
}

android {
    namespace = "com.create.feature.apps"
}

dependencies {
    implementation(project(":core:chat"))
    implementation(project(":core:ai"))
    implementation(project(":core:common"))
    implementation(project(":core:ui"))
    implementation(project(":core:designsystem"))
    implementation(project(":game"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.hilt.navigation.compose)
}
