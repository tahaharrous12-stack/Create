plugins {
    id("create.android.library")
    id("create.hilt")
}

android {
    namespace = "com.create.agent"
}

dependencies {
    implementation(project(":core:ai"))
    implementation(project(":core:chat"))
    implementation(project(":core:common"))
    implementation(project(":data:providers"))
    implementation(project(":data:db"))
    implementation(project(":data:files"))
    implementation(project(":sandbox"))

    implementation(libs.okhttp)
    implementation(libs.jgit)
    implementation(libs.eddsa)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
