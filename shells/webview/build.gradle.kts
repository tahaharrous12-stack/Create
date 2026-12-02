plugins {
    id("create.android.library")
}

android {
    namespace = "com.create.shells.webview"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:apkbuild"))

    implementation(libs.androidx.webkit)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    // Compose BOM platform + libs (managed by BOM, no version needed)
    implementation(platform(libs.androidx.compose.bom.get()))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
}