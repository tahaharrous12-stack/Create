plugins {
    id("create.android.library")
}

android {
    namespace = "com.create.sandbox"
}

dependencies {
    implementation(project(":core:common"))

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
}
