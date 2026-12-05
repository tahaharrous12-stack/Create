plugins {
    id("create.android.library")
    id("create.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.create.agent"
}

dependencies {
    implementation(project(":core:ai"))
    implementation(project(":core:chat"))
    implementation(project(":core:common"))
    implementation(project(":core:security"))
    implementation(project(":data:providers"))
    implementation(project(":data:db"))
    implementation(project(":data:files"))
    implementation(project(":sandbox"))

    implementation(libs.okhttp)
    implementation(libs.jgit)
    implementation(libs.eddsa)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    // KSP2 necesita las anotaciones (HiltWorker, Assisted) también en el
    // classpath del procesador, como hilt-android para @Singleton.
    ksp(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
}
