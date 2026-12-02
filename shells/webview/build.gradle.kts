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
    implementation(libs.composeBomPlatform)
    implementation(libs.androidxComposeMaterial3)
    implementation(libs.androidxComposeUiToolingPreview)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
}