plugins {
    id("create.android.library")
    id("create.android.compose")
}

android {
    namespace = "com.create.core.designsystem"
}

dependencies {
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.ui)
    api(libs.androidx.compose.ui.graphics)

    implementation(project(":core:common"))

    debugImplementation(libs.androidx.compose.ui.tooling)
}
