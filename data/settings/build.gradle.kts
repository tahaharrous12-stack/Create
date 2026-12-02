plugins {
    id("create.android.library")
    id("create.hilt")
}

android {
    namespace = "com.create.data.settings"
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":data:providers"))

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
