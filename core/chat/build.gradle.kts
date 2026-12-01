plugins {
    id("create.android.library")
}

android {
    namespace = "com.create.core.chat"
}

dependencies {
    api(project(":core:model"))
    api(project(":core:ai"))
    implementation(project(":core:common"))

    testImplementation(libs.junit4)
}
