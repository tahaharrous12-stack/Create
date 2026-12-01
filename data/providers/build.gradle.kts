plugins {
    id("create.android.library")
    id("create.hilt")
}

android {
    namespace = "com.create.data.providers"
}

dependencies {
    api(project(":core:ai"))
    implementation(project(":core:common"))
    implementation(project(":core:security"))
    implementation(project(":data:db"))

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
