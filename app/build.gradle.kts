plugins {
    id("create.android.application")
    id("create.android.compose")
    id("create.hilt")
}

android {
    namespace = "com.create.app"

    defaultConfig {
        applicationId = "com.create.app"
        versionCode = 1
        versionName = "0.3.0"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))

    implementation(project(":feature:chat"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:projects"))
    implementation(project(":feature:code"))
    implementation(project(":feature:autoimage"))
    implementation(project(":feature:autovideo"))
    implementation(project(":feature:apps"))
    implementation(project(":game"))

    // Solo para la agregación de DI (Hilt); la UI no usa data directamente.
    implementation(project(":data:chats"))
    implementation(project(":data:settings"))
    implementation(project(":data:providers"))
    implementation(project(":agent"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
}
