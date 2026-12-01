plugins {
    id("create.android.library")
    id("create.android.compose")
}

android {
    namespace = "com.create.core.ui"
}

dependencies {
    api(project(":core:designsystem"))

    api(libs.androidx.compose.material.icons.extended)
}
