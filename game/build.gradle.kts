plugins {
    id("create.android.library")
}

android {
    namespace = "com.create.game"
}

dependencies {
    implementation(libs.androidx.webkit)
}
